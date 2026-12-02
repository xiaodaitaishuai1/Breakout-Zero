using System;
using System.Collections.Generic;

namespace NeonDash
{
    readonly struct Spawn
    {
        public readonly float At, X, Y;
        public readonly DragonKind Kind;
        public readonly GateKind? Gate;

        public Spawn(float at, DragonKind kind, float x, float y)
        {
            At = at;
            X = x;
            Y = y;
            Kind = kind;
            Gate = null;
        }

        public Spawn(float at, GateKind gate, float x)
        {
            At = at;
            X = x;
            Y = .46f;
            Gate = gate;
            Kind = default;
        }
    }

    static class Waves
    {
        public const int Count = 8;
        public const int Interval = 20;

        public static Spawn[][] Create(int stage, Random random)
        {
            var waves = new Spawn[Count][];
            StageTheme theme = StageDefinition.All[stage].Theme;
            for (int wave = 0; wave < waves.Length; wave++)
            {
                var spawns = new List<Spawn>();
                bool opening = stage == 0 && wave == 0;
                bool final = wave == Count - 1;
                int batches = final ? 6 : 5;
                int count = 4 + wave / 3 + stage / 3;
                if (final) spawns.Add(new Spawn(0, DragonKind.Boss, 0, .14f));

                for (int batch = 0; batch < batches; batch++)
                {
                    float at = final ? 2 + batch * 5.6f : .15f + batch * 3.4f;
                    float side = ((wave + batch) % 2 == 0 ? -1 : 1) * .45f;
                    float lane = Lane(theme, side, random);
                    bool core = (batch == 1 || batch == 3 || theme == StageTheme.Chain && batch == 2) &&
                                (!opening || batch != 1);
                    if (opening && batch == 0)
                    {
                        spawns.Add(new Spawn(.12f, DragonKind.Scout, 0, .24f));
                        spawns.Add(new Spawn(.28f, DragonKind.Scout, -.18f, .12f));
                        spawns.Add(new Spawn(.34f, DragonKind.Scout, .18f, .09f));
                        spawns.Add(new Spawn(.50f, DragonKind.Scout, 0, .07f));
                        AddCore(spawns, 2.55f, 0, 5, false);
                        continue;
                    }
                    if (core)
                    {
                        AddCore(spawns, at, lane, count, theme == StageTheme.Chain);
                        continue;
                    }
                    AddRows(spawns, theme, wave, batch, count, at, lane, random);
                }

                float damageLane = opening ? .36f : (wave % 2 == 0 ? .32f : -.32f);
                spawns.Add(new Spawn(4.05f, GateKind.Damage, damageLane));
                spawns.Add(new Spawn(final ? 18f : 11.5f, GateKind.Drone, -damageLane));
                spawns.Sort((left, right) => left.At.CompareTo(right.At));
                waves[wave] = spawns.ToArray();
            }
            return waves;
        }

        static float Lane(StageTheme theme, float side, Random random)
        {
            switch (theme)
            {
                case StageTheme.Center: return (float)(random.NextDouble() - .5) * .38f;
                case StageTheme.Flanks:
                case StageTheme.Rush:
                case StageTheme.Pincer: return side;
                default: return (float)(random.NextDouble() - .5) * .90f;
            }
        }

        static void AddCore(List<Spawn> spawns, float at, float lane, int escorts, bool doubleCore)
        {
            spawns.Add(new Spawn(at, DragonKind.Core, lane, .24f));
            if (doubleCore) spawns.Add(new Spawn(at, DragonKind.Core, Inside(lane + .29f), .16f));
            for (int i = 0; i < escorts; i++)
            {
                float offset = (.17f + i % 3 * .085f) * (i % 2 == 0 ? -1 : 1);
                if (lane + offset < -.82f || lane + offset > .82f) offset = -offset;
                spawns.Add(new Spawn(at + .03f * (i % 2), DragonKind.Scout, lane + offset, .095f + i % 3 * .022f));
            }
        }

        static void AddRows(List<Spawn> spawns, StageTheme theme, int wave, int batch,
                            int count, float at, float lane, Random random)
        {
            for (int i = 0; i < count; i++)
            {
                int row = i / 4;
                int rowSize = Math.Min(4, count - row * 4);
                float center = theme == StageTheme.Pincer && row > 0 ? -lane : lane;
                center = Math.Max(-.58f, Math.Min(.58f, center));
                float x = center + (i % 4 - (rowSize - 1) * .5f) * .135f;
                float scatter = (float)(random.NextDouble() - .5) * .04f;
                DragonKind kind = Kind(theme, wave, batch, i);
                spawns.Add(new Spawn(at + row * .28f + i % 4 * .075f, kind, Inside(x + scatter), .17f - row * .048f));
            }
        }

        static DragonKind Kind(StageTheme theme, int wave, int batch, int slot)
        {
            if ((theme == StageTheme.Elite || theme == StageTheme.Crown) && batch == 2 && slot == 0)
                return DragonKind.Elite;
            if (theme == StageTheme.Ranged && slot % 3 == 0 ||
                (theme == StageTheme.Elite || theme == StageTheme.Crown) && slot == 1 ||
                wave >= 4 && batch == 4 && slot == 0)
                return DragonKind.Shooter;
            if (theme == StageTheme.Armor && slot % 3 == 1 ||
                theme == StageTheme.Guard && slot % 2 == 0 ||
                wave >= 2 && batch == 2 && slot == 0)
                return DragonKind.Armor;
            if ((theme == StageTheme.Rush || theme == StageTheme.Pincer || theme == StageTheme.Crown) && slot % 2 == 1)
                return DragonKind.Runner;
            return DragonKind.Scout;
        }

        static float Inside(float value) => Math.Max(-.82f, Math.Min(.82f, value));
    }
}
