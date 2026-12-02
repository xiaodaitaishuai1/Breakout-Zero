using UnityEngine;

namespace NeonDash
{
    public sealed partial class DragonDefense
    {
        enum ScreenPage { Home, Stages, Upgrades, Battle }

        const string ProgressKey = "campaign.progress.v1";
        static readonly Color Panel = new Color32(48, 41, 81, 255);
        static readonly Color PanelDark = new Color32(29, 25, 55, 255);
        static readonly MetaSkill[] MetaSkills =
        {
            MetaSkill.Damage, MetaSkill.FireRate, MetaSkill.Hearts, MetaSkill.Lightning, MetaSkill.Ice
        };

        ScreenPage page = ScreenPage.Home;
        ScreenPage upgradesReturn = ScreenPage.Home;
        CampaignProgress progress;
        int currentStage, earnedPoints;
        bool resultRecorded, paused;

        void LoadProgress()
        {
            progress = CampaignProgress.Parse(PlayerPrefs.GetString(ProgressKey, ""));
        }

        void SaveProgress()
        {
            PlayerPrefs.SetString(ProgressKey, progress.Serialize());
            PlayerPrefs.Save();
        }

        void BeginStage(int stage)
        {
            if (stage < 0 || stage >= StageDefinition.All.Length || stage > progress.Unlocked) return;
            currentStage = stage;
            battle.Reset(stage, progress, Random.Range(1, int.MaxValue));
            aim = flash = 0;
            lastBlasts = lastArmor = earnedPoints = 0;
            lastHearts = battle.Hearts;
            pressingPause = false;
            resultRecorded = paused = false;
            page = ScreenPage.Battle;
        }

        void RecordResult()
        {
            if (!battle.Ended || !battle.Won || resultRecorded) return;
            earnedPoints = progress.Complete(currentStage);
            SaveProgress();
            resultRecorded = true;
        }

        void HandleBack()
        {
            switch (page)
            {
                case ScreenPage.Stages: page = ScreenPage.Home; break;
                case ScreenPage.Upgrades: page = upgradesReturn; break;
                case ScreenPage.Battle:
                    if (battle.Ended) page = ScreenPage.Stages;
                    else if (!battle.Choosing) paused = !paused;
                    break;
            }
        }

        void DrawMenu()
        {
            Fill(new Rect(0, 0, Width, height), Back);
            Image(new Rect(-100, -195, 600, 535), glow, Tint(Grid, .38f));
            switch (page)
            {
                case ScreenPage.Home: DrawHome(); break;
                case ScreenPage.Stages: DrawStages(); break;
                case ScreenPage.Upgrades: DrawUpgrades(); break;
            }
        }

        void DrawHome()
        {
            float top = Mathf.Clamp(height * .095f, 54, 95);
            Label(new Rect(24, top, 352, 67), "奶龙守线", 48, White, TextAnchor.MiddleCenter);
            Fill(new Rect(178, top + 75, 44, 4), Gold, 2);

            float artTop = top + 111;
            float artHeight = height - artTop - 166;
            var art = new Rect(24, artTop, 352, artHeight);
            DrawMenuCard(art, PanelDark, Grid);
            GUI.BeginGroup(art);
            Image(new Rect(-15, -10, 382, artHeight + 15), glow, Tint(Gold, .48f));
            float defenseLine = Mathf.Min(artHeight - 35, (artHeight + 210) * .5f);
            for (int i = -2; i <= 1; i++)
                Fill(new Rect(22, defenseLine + i * 32, 308, 1), Tint(Grid, .58f));
            Fill(new Rect(19, defenseLine, 314, 3), Tint(Pink, .72f), 2);
            Image(new Rect(2, defenseLine - 123, 125, 125), armor, Color.white);
            Image(new Rect(225, defenseLine - 121, 123, 123), core, Color.white);
            Image(new Rect(83, defenseLine - 184, 186, 186), scout, Color.white);
            GUI.EndGroup();

            if (MenuButton(new Rect(24, height - 139, 352, 55), "选择关卡", Gold, Night, 24))
                page = ScreenPage.Stages;
            if (MenuButton(new Rect(24, height - 72, 352, 46), "永久升级", Panel, White, 18))
                OpenUpgrades(ScreenPage.Home);
        }

        void DrawStages()
        {
            DrawMenuHeader("选择关卡", ScreenPage.Home);
            int cleared = 0;
            for (int stage = 0; stage < StageDefinition.All.Length; stage++)
            {
                if (progress.IsCleared(stage)) cleared++;
            }
            Label(new Rect(24, 111, 352, 24), $"已通关 {cleared}/{StageDefinition.All.Length}", 15, Muted);

            float rowHeight = Mathf.Clamp((height - 252) / 5, 65, 113);
            for (int stage = 0; stage < StageDefinition.All.Length; stage++)
            {
                var card = new Rect(24 + (stage % 2) * 181, 145 + (stage / 2) * rowHeight, 171, rowHeight - 9);
                DrawStageCard(stage, card);
            }

            if (MenuButton(new Rect(24, height - 67, 352, 45), "永久升级", Panel, White, 18))
                OpenUpgrades(ScreenPage.Stages);
        }

        void DrawStageCard(int index, Rect card)
        {
            var stage = StageDefinition.All[index];
            bool open = index <= progress.Unlocked;
            bool cleared = progress.IsCleared(index);
            bool next = open && !cleared;
            DrawMenuCard(card, open ? Panel : PanelDark, next ? Gold : Grid);
            float contentTop = card.y + (card.height - 60) * .5f;
            var number = new Rect(card.x + 10, contentTop + 6, 30, 26);
            Fill(number, next ? Gold : Grid, 7);
            Label(number, (index + 1).ToString("00"), 14, next ? Night : Muted, TextAnchor.MiddleCenter);
            Label(new Rect(card.x + 48, contentTop + 4, 115, 28), stage.Name, 17, open ? White : Muted);
            string detail = open ? stage.ShortDetail : "通过上一关解锁";
            Label(new Rect(card.x + 11, contentTop + 34, 143, 22), detail, 12, Muted);
            if (cleared) Fill(new Rect(card.xMax - 16, card.y + 9, 6, 6), Ice, 3);
            if (open && GUI.Button(card, GUIContent.none, GUIStyle.none)) BeginStage(index);
        }

        void OpenUpgrades(ScreenPage from)
        {
            upgradesReturn = from;
            page = ScreenPage.Upgrades;
        }

        void DrawUpgrades()
        {
            DrawMenuHeader("永久升级", upgradesReturn);
            Label(new Rect(24, 111, 352, 24), "升级效果从每局开始生效", 15, Muted);
            for (int i = 0; i < MetaSkills.Length; i++)
            {
                var skill = MetaSkills[i];
                var (title, description, accent) = MetaSkillText(skill);
                var card = new Rect(24, 148 + i * 82, 352, 70);
                DrawMenuCard(card, Panel, Grid);
                int level = progress.Level(skill);
                Label(new Rect(card.x + 13, card.y + 7, 194, 24), title, 18, White);
                Label(new Rect(card.x + 13, card.y + 37, 214, 24), description, 13, Muted);
                for (int rank = 0; rank < 3; rank++)
                    Fill(new Rect(card.x + 185 + rank * 14, card.y + 17, 10, 6), rank < level ? accent : Grid, 3);
                int cost = progress.Cost(skill);
                bool canBuy = cost > 0 && progress.Points >= cost;
                string action = cost <= 0 ? "已满级" : $"升级 {cost} 点";
                if (MenuButton(new Rect(card.xMax - 104, card.y + 16, 91, 38), action,
                    canBuy ? Gold : PanelDark, canBuy ? Night : Muted, 14, canBuy) &&
                    progress.Purchase(skill))
                    SaveProgress();
            }
        }

        void DrawMenuHeader(string title, ScreenPage back)
        {
            if (MenuButton(new Rect(24, 20, 68, 35), "返回", Panel, White, 15)) page = back;
            var points = new Rect(254, 20, 122, 35);
            Fill(points, PanelDark, 11);
            Label(points, $"升级点 {progress.Points}", 14, Gold, TextAnchor.MiddleCenter);
            Label(new Rect(24, 67, 352, 43), title, 33, White);
        }

        void DrawPauseButton(Rect bounds)
        {
            if (!battle.Ended && !battle.Choosing && !paused &&
                MenuButton(bounds, "暂停", Panel, White, 14)) paused = true;
        }

        void DrawBattleOverlay()
        {
            if (!battle.Ended && !paused && !battle.Choosing) return;
            Fill(new Rect(0, 0, Width, height), Tint(Night, .80f));
            if (battle.Ended) DrawResult();
            else if (paused) DrawPause();
            else DrawPerks();
        }

        void DrawPause()
        {
            float y = (height - 236) * .5f;
            DrawMenuCard(new Rect(24, y, 352, 236), PanelDark, Grid);
            Label(new Rect(40, y + 19, 320, 42), "暂停", 32, White, TextAnchor.MiddleCenter);
            if (MenuButton(new Rect(46, y + 85, 308, 52), "继续守线", Gold, Night, 20))
                paused = false;
            if (MenuButton(new Rect(46, y + 154, 308, 46), "返回关卡", Panel, White, 18))
                page = ScreenPage.Stages;
        }

        void DrawPerks()
        {
            float panelHeight = 99 + battle.Choices.Count * 75;
            float y = (height - panelHeight) * .5f;
            DrawMenuCard(new Rect(24, y, 352, panelHeight), PanelDark, Grid);
            Label(new Rect(44, y + 15, 312, 34), "选择本局强化", 27, White);
            Label(new Rect(44, y + 51, 312, 24), "选择后继续守线", 15, Muted);
            for (int i = 0; i < battle.Choices.Count; i++)
            {
                var perk = battle.Choices[i];
                var (title, description, accent) = PerkText(perk);
                var card = new Rect(43, y + 81 + i * 75, 314, 62);
                DrawMenuCard(card, Panel, Grid);
                Fill(new Rect(card.x + 8, card.y + 10, 4, card.height - 20), accent, 2);
                Label(new Rect(card.x + 23, card.y + 7, 276, 26), title, 18, White);
                Label(new Rect(card.x + 23, card.y + 33, 276, 23), description, 13, Muted);
                if (GUI.Button(card, GUIContent.none, GUIStyle.none) && battle.Choose(perk)) return;
            }
        }

        void DrawResult()
        {
            float y = (height - 351) * .5f;
            DrawMenuCard(new Rect(24, y, 352, 351), PanelDark, Grid);
            Label(new Rect(42, y + 15, 316, 27), StageDefinition.All[currentStage].Name, 18,
                Muted, TextAnchor.MiddleCenter);
            Label(new Rect(42, y + 43, 316, 54), battle.Won ? "守线成功" : "守线失败", 38,
                battle.Won ? Gold : Pink, TextAnchor.MiddleCenter);
            var stats = new Rect(50, y + 115, 300, 55);
            Fill(stats, Panel, 10);
            Label(new Rect(stats.x, stats.y, 150, 55), $"击破 {battle.Kills}", 17, White, TextAnchor.MiddleCenter);
            Label(new Rect(stats.x + 150, stats.y, 150, 55), $"最大连爆 {battle.LargestBlast}", 17,
                White, TextAnchor.MiddleCenter);
            string reward = battle.Won ? $"+{earnedPoints} 升级点" :
                battle.Hearts > 0 ? "首领未击破" : "防线失守";
            Label(new Rect(42, y + 180, 316, 31), reward, 18, battle.Won ? Gold : Muted, TextAnchor.MiddleCenter);
            bool next = battle.Won && currentStage + 1 < StageDefinition.All.Length;
            if (MenuButton(new Rect(50, y + 223, 300, 50), next ? "进入下一关" : "重玩本关", Gold, Night, 20))
                BeginStage(next ? currentStage + 1 : currentStage);
            if (next)
            {
                if (MenuButton(new Rect(50, y + 285, 143, 45), "重玩本关", Panel, White, 16))
                    BeginStage(currentStage);
                if (MenuButton(new Rect(207, y + 285, 143, 45), "返回关卡", Panel, White, 16))
                    page = ScreenPage.Stages;
            }
            else if (MenuButton(new Rect(50, y + 285, 300, 45), "返回关卡", Panel, White, 17))
                page = ScreenPage.Stages;
        }

        static void DrawMenuCard(Rect rect, Color background, Color border)
        {
            Fill(rect, border, 14);
            Fill(new Rect(rect.x + 1, rect.y + 1, rect.width - 2, rect.height - 2), background, 13);
        }

        bool MenuButton(Rect rect, string text, Color background, Color foreground, int size, bool enabled = true)
        {
            Fill(rect, background, 11);
            Label(rect, text, size, foreground, TextAnchor.MiddleCenter);
            return enabled && GUI.Button(rect, GUIContent.none, GUIStyle.none);
        }

        static (string, string, Color) MetaSkillText(MetaSkill skill)
        {
            switch (skill)
            {
                case MetaSkill.Damage: return ("开局伤害", "提高开局的单发伤害", Gold);
                case MetaSkill.FireRate: return ("开局攻速", "提高开局的射击速度", Gold);
                case MetaSkill.Hearts: return ("防线生命", "增加开局生命上限", Pink);
                case MetaSkill.Lightning: return ("连锁闪电", "解锁并强化开局的跳跃闪电", Gold);
                case MetaSkill.Ice: return ("冰冻弹", "解锁并强化开局的减速弹", Ice);
                default: throw new System.ArgumentOutOfRangeException(nameof(skill));
            }
        }

        static (string, string, Color) PerkText(Perk perk)
        {
            switch (perk)
            {
                case Perk.Damage: return ("伤害提升", "提高每发子弹的伤害", Gold);
                case Perk.FireRate: return ("攻速提升", "加快炮台射击", Gold);
                case Perk.Pierce: return ("穿透弹", "让子弹穿过更多敌人", Ice);
                case Perk.Lightning: return ("连锁闪电", "对附近敌人造成跳跃伤害", Gold);
                case Perk.Ice: return ("冰冻弹", "减缓被击中的敌人", Ice);
                case Perk.Shockwave: return ("震荡波", "击破敌人时伤及周围", Pink);
                case Perk.Drone: return ("增援", "增加同行射击的炮台", Ice);
                case Perk.Repair: return ("防线修复", "恢复受损的防线生命", Pink);
                default: throw new System.ArgumentOutOfRangeException(nameof(perk));
            }
        }
    }
}
