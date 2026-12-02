using System;
using System.Collections.Generic;

namespace NeonDash
{
    enum DragonKind { Scout, Armor, Core, Runner, Shooter, Elite, Boss }
    enum EffectKind { Hit, Defeat, ArmorBreak, Blast, Leak, Lightning, Shockwave, Gate }
    enum GateKind { Damage, Drone }
    enum Perk { Damage, FireRate, Pierce, Lightning, Ice, Shockwave, Drone, Repair }
    enum BattlePhase { Fighting, Choosing, Won, Lost, TimedOut }

    sealed class Dragon
    {
        public DragonKind Kind;
        public float X, Y, HitFlash, Hp, Armor, MaxHp, MaxArmor, Frozen, NextAttack;
        public float Radius => Kind == DragonKind.Boss ? .24f : Kind == DragonKind.Scout ? .101f : .142f;
    }

    sealed class Shot
    {
        public float X, Y;
        public int Remaining;
    }

    sealed class Effect
    {
        public EffectKind Kind;
        public float X, Y, Age, X2, Y2;
        public int Chain;
        public GateKind Gate;
        public float Reward;
    }

    sealed class Strike
    {
        public float X, Y, FromX, Remaining, Radius;
        public Dragon Source;
    }

    sealed class Gate
    {
        public readonly GateKind Kind;
        public readonly float X;
        public float Y;
        readonly float capacity;
        float charge;
        public bool Paid;
        public float Progress => charge / capacity;
        public bool Full => charge >= capacity;

        public Gate(GateKind kind, float x, float y, float capacity)
        {
            Kind = kind;
            X = x;
            Y = y;
            this.capacity = capacity;
        }

        public void Charge(float amount) => charge = Math.Min(capacity, charge + amount);
    }

    sealed class Battle
    {
        public const float Duration = 180;
        public const int WaveCount = Waves.Count;
        public const float DefenseLine = .92f;
        public const float BlastWidth = .52f;
        public const float BlastHeight = .19f;
        public const float GateRadius = .21f;
        const float GateSpeed = .044f;
        const float ShotSpeed = 1.68f;
        const int MaxDrones = 4;
        static readonly Perk[] AllPerks = (Perk[])Enum.GetValues(typeof(Perk));

        public readonly List<Dragon> Enemies = new List<Dragon>();
        public readonly List<Shot> Shots = new List<Shot>();
        public readonly List<Effect> Effects = new List<Effect>();
        public readonly List<Gate> Gates = new List<Gate>();
        public readonly List<Strike> Attacks = new List<Strike>();
        readonly Queue<Dragon> cores = new Queue<Dragon>();
        readonly List<Dragon> contacts = new List<Dragon>();
        readonly List<Gate> chargedThisStep = new List<Gate>();
        readonly List<Perk> options = new List<Perk>(3);
        readonly List<Perk> pool = new List<Perk>();
        readonly List<Dragon> chain = new List<Dragon>(4);
        static readonly Comparison<Dragon> FrontFirst = (first, second) => second.Y.CompareTo(first.Y);
        Spawn[][] waves;
        Random random;
        int stage, nextSpawn, pierce, shockwave;
        float fireIn, lightningIn, shockwaveIn, droneCount, damage, rate;

        public float Time { get; private set; }
        public float Player { get; private set; }
        public int Wave { get; private set; } = 1;
        public int Hearts { get; private set; } = 8;
        public int MaxHearts { get; private set; } = 8;
        public int Kills { get; private set; }
        public int CoreBlasts { get; private set; }
        public int LargestBlast { get; private set; }
        public int ArmorBreaks { get; private set; }
        public int Lightning { get; private set; }
        public int Ice { get; private set; }
        public float Damage => damage;
        public float FireRate => rate;
        public int Drones => (int)droneCount;
        public BattlePhase Phase { get; private set; }
        public bool Choosing => Phase == BattlePhase.Choosing;
        public bool Won => Phase == BattlePhase.Won;
        public bool Ended => Phase == BattlePhase.Won || Phase == BattlePhase.Lost || Phase == BattlePhase.TimedOut;
        public IReadOnlyList<Perk> Choices => options;
        public float WaveProgress => Clamp01((Time - (Wave - 1) * Waves.Interval) / (Wave == WaveCount ? 40f : 20f));

        public void Reset(int stageIndex, CampaignProgress progress, int seed)
        {
            stage = stageIndex;
            random = new Random(seed);
            waves = Waves.Create(stageIndex, random);
            Enemies.Clear();
            Shots.Clear();
            Effects.Clear();
            Gates.Clear();
            Attacks.Clear();
            cores.Clear();
            options.Clear();
            Time = Player = fireIn = lightningIn = shockwaveIn = 0;
            nextSpawn = Kills = CoreBlasts = LargestBlast = ArmorBreaks = pierce = shockwave = 0;
            Wave = 1;
            MaxHearts = Hearts = 8 + progress.Level(MetaSkill.Hearts);
            damage = 1 + progress.Level(MetaSkill.Damage) * .22f;
            rate = 6.8f + progress.Level(MetaSkill.FireRate) * .55f;
            droneCount = 1;
            Lightning = progress.Level(MetaSkill.Lightning);
            Ice = progress.Level(MetaSkill.Ice);
            Phase = BattlePhase.Fighting;
        }

        public void Step(float dt, float aim)
        {
            if (Phase != BattlePhase.Fighting || waves == null || dt <= 0) return;
            float cutoff = Wave == WaveCount ? Duration : Wave * Waves.Interval;
            dt = Math.Min(dt, Math.Min(.05f, cutoff - Time));
            Time = Math.Min(cutoff, Time + dt);
            float elapsed = Time - (Wave - 1) * Waves.Interval;
            Spawn[] spawns = waves[Wave - 1];
            while (nextSpawn < spawns.Length && spawns[nextSpawn].At <= elapsed) SpawnTarget(spawns[nextSpawn++]);

            Player += (Clamp(aim, -.86f, .86f) - Player) * Math.Min(1, dt * 15);
            lightningIn -= dt;
            shockwaveIn -= dt;
            foreach (Effect effect in Effects) effect.Age += dt;
            Effects.RemoveAll(effect => effect.Age >= .80f);
            AdvanceTargets(dt);
            if (Hearts == 0)
            {
                Phase = BattlePhase.Lost;
                return;
            }
            Fire(dt);
            AdvanceShots(dt);
            if (Won) return;
            ResolveLine();
            if (!Ended && Time >= cutoff)
            {
                if (Wave == WaveCount) Phase = BattlePhase.TimedOut;
                else Offer();
            }
        }

        public bool Choose(Perk perk)
        {
            if (!Choosing || !options.Contains(perk)) return false;
            switch (perk)
            {
                case Perk.Damage: damage += .55f; break;
                case Perk.FireRate: rate += .95f; break;
                case Perk.Pierce: pierce++; break;
                case Perk.Lightning: Lightning++; break;
                case Perk.Ice: Ice++; break;
                case Perk.Shockwave: shockwave++; break;
                case Perk.Drone: droneCount = Math.Min(MaxDrones, droneCount + 1); break;
                case Perk.Repair: Hearts = Math.Min(MaxHearts, Hearts + 3); break;
            }
            options.Clear();
            Wave++;
            nextSpawn = 0;
            Phase = BattlePhase.Fighting;
            return true;
        }

        void Offer()
        {
            options.Clear();
            pool.Clear();
            foreach (Perk perk in AllPerks)
            {
                if (perk == Perk.Drone && Drones >= MaxDrones || perk == Perk.Pierce && pierce >= 3 ||
                    perk == Perk.Lightning && Lightning >= 4 || perk == Perk.Ice && Ice >= 4 ||
                    perk == Perk.Shockwave && shockwave >= 3 || perk == Perk.Repair && Hearts == MaxHearts)
                    continue;
                pool.Add(perk);
            }
            if (Wave <= 2 && Drones == 1 && pierce == 0)
            {
                Perk growth = random.Next(2) == 0 ? Perk.Pierce : Perk.Drone;
                options.Add(growth);
                pool.Remove(growth);
            }
            while (pool.Count > 0 && options.Count < 3)
            {
                int index = random.Next(pool.Count);
                options.Add(pool[index]);
                pool.RemoveAt(index);
            }
            Phase = BattlePhase.Choosing;
        }

        void SpawnTarget(Spawn spawn)
        {
            if (spawn.Gate.HasValue)
            {
                GateKind gate = spawn.Gate.Value;
                float capacity = (gate == GateKind.Damage ? 11 : 9) + (Wave - 1) * 2 + stage;
                Gates.Add(new Gate(gate, spawn.X, spawn.Y, capacity));
                return;
            }
            float hp, armor = 0, threat = stage * .12f + (Wave - 1) * .11f;
            switch (spawn.Kind)
            {
                case DragonKind.Armor: hp = 2 + threat; armor = 2.2f + threat; break;
                case DragonKind.Core: hp = 2 + threat * .60f; break;
                case DragonKind.Runner: hp = 1 + threat * .40f; break;
                case DragonKind.Shooter: hp = 2 + threat * .75f; break;
                case DragonKind.Elite: hp = 4 + threat * 1.25f; armor = 2 + threat; break;
                case DragonKind.Boss: hp = StageDefinition.All[stage].BossHealth; break;
                default: hp = 1 + threat * .45f; break;
            }
            Enemies.Add(new Dragon { Kind = spawn.Kind, X = spawn.X, Y = spawn.Y,
                Hp = hp, MaxHp = hp, Armor = armor, MaxArmor = armor, NextAttack = Time + 2 });
        }

        void AdvanceTargets(float dt)
        {
            foreach (Gate gate in Gates) gate.Y += GateSpeed * dt;
            foreach (Dragon enemy in Enemies)
            {
                enemy.HitFlash -= dt;
                enemy.Frozen -= dt;
                enemy.Y += Speed(enemy) * dt;
                if (enemy.Kind == DragonKind.Boss) enemy.X = (float)Math.Sin((Time - 140) * .82f) * .38f;
                if (enemy.Kind != DragonKind.Boss && enemy.Kind != DragonKind.Shooter) continue;
                bool boss = enemy.Kind == DragonKind.Boss;
                if ((!boss && enemy.Y < .28f) || Time < enemy.NextAttack) continue;
                Attacks.Add(new Strike { X = Player, Y = enemy.Y, FromX = enemy.X, Source = enemy, Radius = .16f,
                    Remaining = boss ? 1.25f : 1.05f });
                enemy.NextAttack = Time + (boss ? 4.9f - stage * .12f : 6);
            }

            for (int i = Attacks.Count - 1; i >= 0; i--)
            {
                Strike attack = Attacks[i];
                attack.Remaining -= dt;
                if (attack.Remaining > 0) continue;
                if (Math.Abs(attack.X - Player) <= attack.Radius)
                {
                    Hearts = Math.Max(0, Hearts - 1);
                    AddEffect(EffectKind.Leak, attack.X, DefenseLine);
                }
                Attacks.RemoveAt(i);
            }
        }

        float Speed(Dragon enemy)
        {
            float speed;
            switch (enemy.Kind)
            {
                case DragonKind.Boss: speed = .011f; break;
                case DragonKind.Armor:
                case DragonKind.Elite: speed = .077f; break;
                case DragonKind.Runner: speed = .145f; break;
                case DragonKind.Shooter: speed = .085f; break;
                default: speed = .102f; break;
            }
            return enemy.Frozen > 0 && enemy.Kind != DragonKind.Boss ? speed * (1 - .115f * Ice) : speed;
        }

        void Fire(float dt)
        {
            fireIn -= dt;
            if (fireIn > 0) return;
            fireIn += 1 / rate;
            for (int i = 0; i < Drones; i++)
                Shots.Add(new Shot { X = Muzzle(i), Y = DefenseLine, Remaining = 1 + pierce });
        }

        public float Muzzle(int index) => Clamp(Player + (index - (Drones - 1) * .5f) * .074f, -.94f, .94f);

        void AdvanceShots(float dt)
        {
            for (int i = Shots.Count - 1; i >= 0 && !Won; i--)
            {
                Shot shot = Shots[i];
                float previous = shot.Y;
                shot.Y -= ShotSpeed * dt;
                contacts.Clear();
                chargedThisStep.Clear();
                foreach (Dragon enemy in Enemies)
                {
                    if (enemy.Hp == 0 || Math.Abs(shot.X - enemy.X) > enemy.Radius) continue;
                    float front = enemy.Y + .038f;
                    if (shot.Y <= front && previous >= front - Speed(enemy) * dt) contacts.Add(enemy);
                }
                if (contacts.Count > 1) contacts.Sort(FrontFirst);
                foreach (Dragon enemy in contacts)
                {
                    if (enemy.Hp == 0) continue;
                    ChargeGates(shot, previous, enemy.Y + .038f, dt);
                    previous = enemy.Y + .038f;
                    shot.Remaining--;
                    Hit(enemy, damage);
                    if (!Won && enemy.Hp == 0) Shockwave(enemy);
                    if (!Won) ChainLightning(enemy);
                    if (!Won) ResolveBlasts();
                    if (shot.Remaining == 0 || Won) break;
                }
                if (shot.Remaining > 0 && !Won) ChargeGates(shot, previous, shot.Y, dt);
                if (shot.Remaining == 0 || shot.Y < 0) Shots.RemoveAt(i);
            }
        }

        void ChargeGates(Shot shot, float previous, float front, float dt)
        {
            foreach (Gate gate in Gates)
            {
                if (gate.Paid || Math.Abs(shot.X - gate.X) > GateRadius ||
                    front > gate.Y || previous <= gate.Y - GateSpeed * dt ||
                    chargedThisStep.Contains(gate)) continue;
                chargedThisStep.Add(gate);
                gate.Charge(damage);
                if (gate.Full) Pay(gate);
            }
        }

        void Hit(Dragon enemy, float force)
        {
            enemy.HitFlash = .10f;
            if (Ice > 0) enemy.Frozen = .90f + Ice * .17f;
            if (enemy.Armor > 0)
            {
                float absorbed = Math.Min(enemy.Armor, force);
                enemy.Armor -= absorbed;
                force -= absorbed;
                if (enemy.Armor == 0)
                {
                    ArmorBreaks++;
                    AddEffect(EffectKind.ArmorBreak, enemy.X, enemy.Y);
                }
            }
            enemy.Hp = Math.Max(0, enemy.Hp - force);
            if (enemy.Hp > 0)
            {
                if (enemy.Kind != DragonKind.Boss) AddEffect(EffectKind.Hit, enemy.X, enemy.Y);
                return;
            }
            Kills++;
            if (enemy.Kind == DragonKind.Boss)
            {
                AddEffect(EffectKind.Blast, enemy.X, enemy.Y);
                Phase = BattlePhase.Won;
            }
            else if (enemy.Kind == DragonKind.Core) cores.Enqueue(enemy);
            else AddEffect(EffectKind.Defeat, enemy.X, enemy.Y);
        }

        void ChainLightning(Dragon origin)
        {
            if (Lightning == 0 || lightningIn > 0) return;
            chain.Clear();
            chain.Add(origin);
            for (int i = 0; i < Lightning && !Won; i++)
            {
                Dragon closest = null;
                float distance = 1;
                foreach (Dragon enemy in Enemies)
                {
                    if (enemy.Hp == 0 || chain.Contains(enemy)) continue;
                    float range = Distance(origin, enemy, .42f, .17f);
                    if (range >= distance) continue;
                    closest = enemy;
                    distance = range;
                }
                if (closest == null) break;
                var arc = AddEffect(EffectKind.Lightning, origin.X, origin.Y);
                arc.X2 = closest.X;
                arc.Y2 = closest.Y;
                lightningIn = .82f;
                chain.Add(closest);
                Hit(closest, .85f + Lightning * .55f);
                origin = closest;
            }
        }

        void Shockwave(Dragon origin)
        {
            if (shockwave == 0 || shockwaveIn > 0) return;
            shockwaveIn = 1.15f;
            AddEffect(EffectKind.Shockwave, origin.X, origin.Y);
            foreach (Dragon enemy in Enemies)
            {
                if (Won) break;
                if (enemy.Hp > 0 && Distance(origin, enemy, .33f, .10f) <= 1) Hit(enemy, .5f + shockwave);
            }
        }

        void ResolveBlasts()
        {
            if (cores.Count == 0) return;
            int startingKills = Kills;
            Effect firstBlast = null;
            while (cores.Count > 0 && !Won)
            {
                Dragon core = cores.Dequeue();
                Effect blast = AddEffect(EffectKind.Blast, core.X, core.Y);
                if (firstBlast == null) firstBlast = blast;
                CoreBlasts++;
                foreach (Dragon enemy in Enemies)
                {
                    if (Won) break;
                    if (enemy.Hp > 0 && Distance(core, enemy, BlastWidth, BlastHeight) <= 1)
                        Hit(enemy, 3 + (Wave - 1) * .26f);
                }
            }
            if (firstBlast != null)
            {
                firstBlast.Chain = Kills - startingKills;
                LargestBlast = Math.Max(LargestBlast, firstBlast.Chain);
            }
        }

        void ResolveLine()
        {
            for (int i = Enemies.Count - 1; i >= 0; i--)
            {
                Dragon enemy = Enemies[i];
                if (enemy.Hp > 0 && enemy.Y < DefenseLine) continue;
                if (enemy.Hp > 0)
                {
                    Hearts = Math.Max(0, Hearts - (enemy.Kind == DragonKind.Elite ? 2 : 1));
                    AddEffect(EffectKind.Leak, enemy.X, enemy.Y);
                }
                Attacks.RemoveAll(attack => attack.Source == enemy);
                Enemies.RemoveAt(i);
            }
            for (int i = Gates.Count - 1; i >= 0; i--)
            {
                Gate gate = Gates[i];
                if (!gate.Paid && gate.Y < DefenseLine) continue;
                if (!gate.Paid) Pay(gate);
                Gates.RemoveAt(i);
            }
            if (Hearts == 0) Phase = BattlePhase.Lost;
        }

        void Pay(Gate gate)
        {
            gate.Paid = true;
            float reward = gate.Kind == GateKind.Damage ? gate.Progress * .35f :
                Math.Min(MaxDrones - droneCount, gate.Progress * .65f);
            if (reward == 0) return;
            if (gate.Kind == GateKind.Damage) damage += reward;
            else droneCount += reward;
            var effect = AddEffect(EffectKind.Gate, gate.X, gate.Y);
            effect.Gate = gate.Kind;
            effect.Reward = reward;
        }

        Effect AddEffect(EffectKind kind, float x, float y)
        {
            var effect = new Effect { Kind = kind, X = x, Y = y };
            Effects.Add(effect);
            return effect;
        }

        static float Distance(Dragon origin, Dragon target, float width, float height)
        {
            float dx = (target.X - origin.X) / width;
            float dy = (target.Y - origin.Y) / height;
            return dx * dx + dy * dy;
        }

        static float Clamp(float value, float low, float high) => Math.Min(high, Math.Max(low, value));
        static float Clamp01(float value) => Clamp(value, 0, 1);
    }
}
