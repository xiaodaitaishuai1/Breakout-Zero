using System;
using NeonDash;

static class BattleSmoke
{
    static void Main()
    {
        var battle = new Battle();
        for (int frame = 0; frame < 330; frame++) battle.Step(1f / 60, 0);
        Require(battle.LargestBlast >= 4, "The first core must take at least four escorts with it.");
        Require(battle.Hearts == 6, "The opening formation must leave time to line up a shot.");

        for (int frame = 0; frame < 150; frame++) battle.Step(1f / 60, -.57f);
        Require(battle.ArmorBreaks > 0, "Firing down the left lane must visibly break armor.");

        for (int frame = 0; frame < 120; frame++) battle.Step(1f / 60, .57f);
        Require(battle.CoreBlasts >= 2, "The right lane must offer a second explosion.");

        for (int frame = 0; frame < 720; frame++)
            battle.Step(1f / 60, frame % 120 < 60 ? -.57f : .57f);
        Require(battle.Ended && battle.Time <= Battle.Duration, "A run must finish within 20 seconds.");

        battle.Reset();
        Require(!battle.Ended && battle.Time == 0 && battle.Kills == 0 && battle.Hearts == 6 &&
                battle.Enemies.Count == 0 && battle.Shots.Count == 0 && battle.Effects.Count == 0,
            "Retry must clear the previous run.");
        Console.WriteLine("Opening blast, armor break, second blast, end and retry passed.");
    }

    static void Require(bool condition, string reason)
    {
        if (!condition) throw new InvalidOperationException(reason);
    }
}
