using System;
using System.Globalization;

namespace NeonDash
{
    enum MetaSkill { Damage, FireRate, Hearts, Lightning, Ice }

    sealed class CampaignProgress
    {
        const int StageMask = (1 << 10) - 1;
        readonly int[] levels = new int[5];
        int cleared;

        public int Points { get; private set; }

        public int Unlocked
        {
            get
            {
                int stage = 0;
                while (stage < StageDefinition.All.Length - 1 && IsCleared(stage)) stage++;
                return stage;
            }
        }

        public bool IsCleared(int stage) =>
            stage >= 0 && stage < StageDefinition.All.Length && (cleared & (1 << stage)) != 0;

        public int Complete(int stage)
        {
            if (stage < 0 || stage > Unlocked) return 0;
            int award = IsCleared(stage) ? 1 : 3;
            cleared |= 1 << stage;
            Points = (int)Math.Min(int.MaxValue, (long)Points + award);
            return award;
        }

        public int Level(MetaSkill skill) => levels[(int)skill];
        public int Cost(MetaSkill skill) => Level(skill) == 3 ? 0 : 2 + Level(skill);

        public bool Purchase(MetaSkill skill)
        {
            int cost = Cost(skill);
            if (cost == 0 || Points < cost) return false;
            Points -= cost;
            levels[(int)skill]++;
            return true;
        }

        public string Serialize()
        {
            int[] values = { 1, Points, cleared, levels[0], levels[1], levels[2], levels[3], levels[4] };
            return string.Join(",", values);
        }

        public static CampaignProgress Parse(string value)
        {
            var result = new CampaignProgress();
            string[] parts = (value ?? "").Split(new[] { ',' });
            if (parts.Length != 8) return result;
            var numbers = new int[parts.Length];
            for (int i = 0; i < parts.Length; i++)
                if (!int.TryParse(parts[i], NumberStyles.None, CultureInfo.InvariantCulture, out numbers[i]))
                    return result;
            if (numbers[0] != 1) return result;
            result.Points = numbers[1];
            int bits = numbers[2] & StageMask;
            // Ignore a cleared bit beyond a missing prerequisite.
            result.cleared = bits & ((bits ^ (bits + 1)) >> 1);
            for (int i = 0; i < result.levels.Length; i++) result.levels[i] = Math.Min(3, numbers[3 + i]);
            return result;
        }
    }

    enum StageTheme { Center, Flanks, Armor, Chain, Rush, Ranged, Pincer, Guard, Elite, Crown }

    sealed class StageDefinition
    {
        public static readonly StageDefinition[] All =
        {
            new StageDefinition("边境哨站", "主路怪群", StageTheme.Center, 650),
            new StageDefinition("交叉防线", "左右交替", StageTheme.Flanks, 725),
            new StageDefinition("装甲工厂", "重甲编队", StageTheme.Armor, 810),
            new StageDefinition("爆裂峡谷", "核心连爆", StageTheme.Chain, 900),
            new StageDefinition("疾风走廊", "快速侧袭", StageTheme.Rush, 990),
            new StageDefinition("雷达前线", "远程预警", StageTheme.Ranged, 1090),
            new StageDefinition("双岔封锁", "双路围攻", StageTheme.Pincer, 1200),
            new StageDefinition("重装壁垒", "装甲护卫", StageTheme.Guard, 1310),
            new StageDefinition("精英集结", "精英混编", StageTheme.Elite, 1430),
            new StageDefinition("核心王座", "最终首领", StageTheme.Crown, 1560)
        };

        public string Name { get; }
        public string ShortDetail { get; }
        public StageTheme Theme { get; }
        public int BossHealth { get; }

        StageDefinition(string name, string detail, StageTheme theme, int bossHealth)
        {
            Name = name;
            ShortDetail = detail;
            Theme = theme;
            BossHealth = bossHealth;
        }
    }
}
