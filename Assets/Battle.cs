using System;
using System.Collections.Generic;

namespace NeonDash
{
    enum DragonKind { Scout, Armor, Core }
    enum EffectKind { Hit, Defeat, ArmorBreak, Blast, Leak }

    sealed class Dragon
    {
        public DragonKind Kind;
        public float X, Y, HitFlash;
        public int Hp, Armor;
        public float Radius => Kind == DragonKind.Scout ? .13f : .18f;
    }

    sealed class Shot
    {
        public float X, Y;
    }

    sealed class Effect
    {
        public EffectKind Kind;
        public float X, Y, Age;
        public int Chain;
    }

    sealed class Battle
    {
        public const float Duration = 20;
        public const float DefenseLine = .92f;
        public const float BlastWidth = .52f;
        public const float BlastHeight = .19f;
        public readonly List<Dragon> Enemies = new List<Dragon>();
        public readonly List<Shot> Shots = new List<Shot>();
        public readonly List<Effect> Effects = new List<Effect>();
        readonly Queue<Dragon> cores = new Queue<Dragon>();
        static readonly float[] Formation = { -.31f, .31f, -.42f, .42f, -.24f };
        static readonly float[] SpawnTimes = { .12f, 2.9f, 5.7f, 8.25f, 11f, 13.75f, 16.25f };
        int batch;
        float fireIn;

        public float Time { get; private set; }
        public float Player { get; private set; }
        public int Hearts { get; private set; } = 6;
        public int Kills { get; private set; }
        public int CoreBlasts { get; private set; }
        public int LargestBlast { get; private set; }
        public int ArmorBreaks { get; private set; }
        public bool Ended => Hearts == 0 || Time >= Duration;

        public void Reset()
        {
            Enemies.Clear();
            Shots.Clear();
            Effects.Clear();
            cores.Clear();
            Time = Player = fireIn = 0;
            batch = Kills = CoreBlasts = LargestBlast = ArmorBreaks = 0;
            Hearts = 6;
        }

        public void Step(float dt, float aim)
        {
            if (Ended || dt <= 0) return;
            dt = Math.Min(dt, Math.Min(.05f, Duration - Time));
            Time = Math.Min(Duration, Time + dt);
            Player += (Clamp(aim, -.86f, .86f) - Player) * Math.Min(1, dt * 15);
            while (batch < SpawnTimes.Length && Time >= SpawnTimes[batch]) Spawn(batch++);

            foreach (Effect effect in Effects) effect.Age += dt;
            Effects.RemoveAll(effect => effect.Age >= .80f);
            foreach (Dragon enemy in Enemies)
            {
                enemy.HitFlash -= dt;
                enemy.Y += dt * (enemy.Kind == DragonKind.Armor ? .113f : .141f);
            }

            fireIn -= dt;
            if (fireIn <= 0)
            {
                Shots.Add(new Shot { X = Player, Y = DefenseLine });
                fireIn += .145f;
            }
            AdvanceShots(dt);
            Enemies.RemoveAll(enemy =>
            {
                if (enemy.Hp == 0) return true;
                if (enemy.Y < DefenseLine) return false;
                Hearts = Math.Max(0, Hearts - 1);
                AddEffect(EffectKind.Leak, enemy);
                return true;
            });
        }

        void Spawn(int index)
        {
            switch (index)
            {
                case 0:
                    Add(DragonKind.Scout, 0, .20f);
                    Add(DragonKind.Scout, -.21f, .14f);
                    Add(DragonKind.Scout, .21f, .10f);
                    break;
                case 1: AddCore(0); break;
                case 2: Add(DragonKind.Armor, -.57f, .18f); break;
                case 3: AddCore(.57f); break;
                case 4:
                    Add(DragonKind.Armor, .50f, .18f);
                    AddCore(-.49f);
                    break;
                case 5: AddCore(.37f); break;
                case 6:
                    Add(DragonKind.Armor, -.63f, .23f);
                    AddCore(.23f);
                    break;
            }
        }

        void AddCore(float x)
        {
            Add(DragonKind.Core, x, .20f);
            // The core leads the formation, leaving a clear shot and keeping escorts in blast range.
            for (int i = 0; i < Formation.Length; i++)
            {
                float offset = x > .45f ? -Math.Abs(Formation[i]) - (i % 2) * .04f :
                    x < -.45f ? Math.Abs(Formation[i]) + (i % 2) * .04f : Formation[i];
                Add(DragonKind.Scout, x + offset, .07f + i * .012f);
            }
        }

        void Add(DragonKind kind, float x, float y)
        {
            Enemies.Add(new Dragon { Kind = kind, X = x, Y = y,
                Hp = kind == DragonKind.Scout ? 1 : kind == DragonKind.Core ? 2 : 4,
                Armor = kind == DragonKind.Armor ? 3 : 0 });
        }

        void AdvanceShots(float dt)
        {
            for (int i = Shots.Count - 1; i >= 0; i--)
            {
                Shot shot = Shots[i];
                float previous = shot.Y;
                shot.Y -= 1.62f * dt;
                Dragon first = null;
                foreach (Dragon enemy in Enemies)
                {
                    if (enemy.Hp == 0 || Math.Abs(shot.X - enemy.X) > enemy.Radius) continue;
                    if (shot.Y <= enemy.Y + .058f && previous >= enemy.Y - .065f &&
                        (first == null || enemy.Y > first.Y)) first = enemy;
                }
                if (first != null)
                {
                    Hit(first, 1);
                    ResolveBlasts();
                }
                if (first != null || shot.Y < 0) Shots.RemoveAt(i);
            }
        }

        void Hit(Dragon enemy, int damage)
        {
            enemy.HitFlash = .11f;
            if (enemy.Armor > 0)
            {
                int absorbed = Math.Min(enemy.Armor, damage);
                enemy.Armor -= absorbed;
                damage -= absorbed;
                if (enemy.Armor == 0)
                {
                    ArmorBreaks++;
                    AddEffect(EffectKind.ArmorBreak, enemy);
                }
            }

            enemy.Hp = Math.Max(0, enemy.Hp - damage);
            if (enemy.Hp > 0)
            {
                AddEffect(EffectKind.Hit, enemy);
                return;
            }
            Kills++;
            if (enemy.Kind == DragonKind.Core) cores.Enqueue(enemy);
            else AddEffect(EffectKind.Defeat, enemy);
        }

        void ResolveBlasts()
        {
            if (cores.Count == 0) return;
            int startingKills = Kills;
            Effect firstBlast = null;
            while (cores.Count > 0)
            {
                Dragon core = cores.Dequeue();
                Effect blast = AddEffect(EffectKind.Blast, core);
                if (firstBlast == null) firstBlast = blast;
                CoreBlasts++;
                foreach (Dragon enemy in Enemies)
                {
                    if (enemy.Hp == 0) continue;
                    float dx = (enemy.X - core.X) / BlastWidth;
                    float dy = (enemy.Y - core.Y) / BlastHeight;
                    if (dx * dx + dy * dy <= 1) Hit(enemy, 3);
                }
            }
            firstBlast.Chain = Kills - startingKills;
            LargestBlast = Math.Max(LargestBlast, firstBlast.Chain);
        }

        Effect AddEffect(EffectKind kind, Dragon enemy)
        {
            var effect = new Effect { Kind = kind, X = enemy.X, Y = enemy.Y };
            Effects.Add(effect);
            return effect;
        }

        static float Clamp(float value, float low, float high) => Math.Min(high, Math.Max(low, value));
    }
}
