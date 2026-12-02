using System;
using System.Linq;
using NeonDash;

static class BattleSmoke
{
    static int Main()
    {
        try { Run(); return 0; }
        catch (Exception failure) { Console.Error.WriteLine(failure.Message); return 1; }
    }

    static void Run()
    {
        var progress = CampaignProgress.Parse("");
        Require(StageDefinition.All.Length == 10 && progress.Unlocked == 0, "Ten stages, one initially unlocked.");
        Require(progress.Complete(1) == 0, "A locked stage cannot award points.");
        Require(progress.Complete(0) == 3 && progress.Unlocked == 1, "First clear grants three points and unlocks the next stage.");
        Require(progress.Complete(0) == 1 && progress.Points == 4, "Replay grants one point.");
        Require(progress.Purchase(MetaSkill.Lightning) && progress.Purchase(MetaSkill.Hearts), "Buy an opening skill and stat.");
        Require(!progress.Purchase(MetaSkill.Damage), "A purchase requires sufficient points.");
        var loaded = CampaignProgress.Parse(progress.Serialize());
        Require(loaded.Unlocked == 1 && loaded.Points == 0 && loaded.IsCleared(0) &&
                loaded.Level(MetaSkill.Lightning) == 1 && loaded.Level(MetaSkill.Hearts) == 1, "Progress round trip.");
        Require(CampaignProgress.Parse("broken").Unlocked == 0, "Invalid save starts safely.");

        var battle = new Battle();
        battle.Reset(0, CampaignProgress.Parse(""), 7);
        while (battle.Time < 5 && !battle.Ended) battle.Step(1f / 60, 0);
        Require(battle.LargestBlast >= 4, "The opening core takes at least four escorts before five seconds.");
        Require(battle.Gates.Count > 0, "A blue gate is present in the opening.");
        while (battle.Time < 8 && !battle.Ended) battle.Step(1f / 60, battle.Gates.Count > 0 ? battle.Gates[0].X : 0);
        Require(battle.Damage > 1, "A fully charged damage gate grants its reward.");

        var partial = new Gate(GateKind.Drone, 0, .5f, 10);
        partial.Charge(4);
        Require(partial.Progress > .39f && partial.Progress < .41f && !partial.Full, "Partial charge is retained.");
        partial.Charge(20);
        Require(partial.Full && partial.Progress == 1, "Charge is capped.");

        var partialDamage = new Gate(GateKind.Damage, -.85f, Battle.DefenseLine - .001f, 10);
        partialDamage.Charge(4);
        battle.Reset(0, CampaignProgress.Parse(""), 7);
        battle.Gates.Add(partialDamage);
        battle.Step(.05f, 0);
        Require(battle.Gates.Count == 0 && Math.Abs(battle.Damage - 1.14f) < .001f,
            "A gate reaching the line pays only its partial reward.");

        while (!battle.Ended && battle.Time < 20) battle.Step(1f / 60, -.86f);
        Require(battle.Phase == BattlePhase.Lost, "Missing the opening formations can exhaust the defense line.");
        battle.Reset(0, loaded, 7);
        Require(battle.Hearts == 9 && battle.Lightning == 1 && battle.Kills == 0, "Purchased stats apply at launch.");
        Play(battle, 0, false, out int choices);
        Require(battle.Won && choices == 7 && battle.Time >= 140 && battle.Time <= 180, "Opening campaign victory with all seven wave choices.");
        battle.Reset(0, loaded, 7);
        Require(battle.Lightning == 1 && battle.Hearts == 9 && battle.Wave == 1, "Retry drops local perks and retains purchases.");

        for (int i = 1; i < 10; i++) loaded.Complete(i);
        battle.Reset(9, loaded, 7);
        Play(battle, 9, true, out choices);
        Require(battle.Won && choices == 7, "The last stage can be cleared with a suitable build.");

        for (int stage = 0; stage < StageDefinition.All.Length; stage++)
        {
            foreach (int seed in new[] { 17, 42, 91 })
            {
                battle.Reset(stage, CampaignProgress.Parse(""), seed);
                Play(battle, stage, stage == 9, out choices);
                Require(battle.Won && choices == 7, $"Stage {stage + 1} must be clearable without farming, seed {seed}.");
            }
        }
        Console.WriteLine("Progress, first blast, full and partial gates, defeat, retry, and 30 campaign simulations passed.");
    }

    static void Play(Battle battle, int stage, bool late, out int choices)
    {
        choices = 0;
        for (int frame = 0; frame < 60 * 182 && !battle.Ended; frame++)
        {
            if (battle.Choosing)
            {
                float frozen = battle.Time;
                battle.Step(.04f, 0);
                Require(battle.Time == frozen && battle.Choices.Distinct().Count() == battle.Choices.Count,
                    "Wave choice pauses time and offers unique perks.");
                var options = battle.Choices;
                Perk[] priority = { Perk.Drone, Perk.Lightning, Perk.Pierce, Perk.Shockwave, Perk.Damage,
                    Perk.FireRate, Perk.Ice, Perk.Repair };
                Perk pick = battle.Hearts <= 3 && options.Contains(Perk.Repair) ? Perk.Repair :
                    priority.First(options.Contains);
                int before = battle.Lightning;
                Require(battle.Choose(pick) && !battle.Choose(pick), "A wave choice applies once.");
                if (pick == Perk.Lightning) Require(battle.Lightning == before + 1, "Local lightning stacks with global lightning.");
                choices++;
            }

            if (battle.Wave == 8) Require(battle.Time >= 140, "Boss wave starts at 2:20.");
            var boss = battle.Enemies.FirstOrDefault(enemy => enemy.Kind == DragonKind.Boss);
            var next = battle.Enemies.Where(enemy => enemy.Hp > 0 && enemy.Kind != DragonKind.Boss)
                .OrderByDescending(enemy => enemy.Y + (enemy.Kind == DragonKind.Core ? .09f : 0)).FirstOrDefault();
            var gate = battle.Gates.FirstOrDefault();
            float aim = next != null && next.Y > .77f ? next.X :
                boss != null ? boss.X : gate != null && gate.Y < .77f && (next == null || next.Y < .52f)
                    ? gate.X : next != null ? next.X : 0;
            var strike = battle.Attacks.FirstOrDefault(attack => attack.Remaining <= .4f && Math.Abs(attack.X - aim) < .19f);
            if (strike != null && (boss == null || battle.Hearts <= 3 || late)) aim = strike.X > 0 ? -.22f : .22f;
            battle.Step(1f / 60, aim);
        }
        Console.WriteLine($"Stage {stage + 1}: {battle.Phase} at {battle.Time:0.00}s, HP {battle.Hearts}, kills {battle.Kills}.");
    }

    static void Require(bool condition, string reason)
    {
        if (!condition) throw new InvalidOperationException(reason);
    }
}
