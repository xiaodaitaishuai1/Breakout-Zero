package com.mobcoding.zerobreakout

private const val LEFT = -.54f
private const val RIGHT = .54f
private fun plus(value: Int) = Gate(GateOp.ADD, value)
private fun times(value: Int) = Gate(GateOp.MULTIPLY, value)
private fun minus(value: Int) = Gate(GateOp.SUBTRACT, value)
private fun row(at: Int, left: Item, right: Item) = Spawn(at.toFloat(),
    listOf(Obstacle(LEFT, left), Obstacle(RIGHT, right)))

val stages = listOf(
    Stage("断电高架", "拖动编队选择增益门，靠近路障会自动开火。", 235f, 13f, listOf(
        row(40, plus(8), minus(2)), row(78, Hazard(4), plus(9)),
        row(116, Block(32, 9), plus(3)), row(159, minus(7), times(2)),
        row(200, plus(12), Hazard(16)),
    ), 160),
    Stage("回声货场", "击碎补给箱能扩编，留意箱体上的耐久值。", 319f, 15f, listOf(
        row(43, plus(10), minus(3)), row(82, plus(4), Block(22, 12)),
        row(123, times(2), Hazard(10)), row(164, Block(57, 15), plus(7)),
        row(208, minus(10), times(2)), row(256, Block(140, 24), Hazard(24)),
        row(299, plus(22), minus(12)),
    ), 460),
    Stage("风暴天桥", "连续两次改道，带着更多无人机进入终点。", 415f, 17f, listOf(
        row(41, minus(2), plus(12)), row(77, times(2), Hazard(8)),
        row(122, plus(8), Block(48, 20)), row(165, Hazard(17), times(2)),
        row(208, plus(23), minus(25)), row(250, Hazard(27), Block(155, 31)),
        row(299, times(2), plus(25)), row(345, minus(50), Block(220, 36)),
        row(387, plus(40), Hazard(60)),
    ), 960),
    Stage("黑潮码头", "在增援和路障之间选路，提前对准目标。", 462f, 19f, listOf(
        row(43, plus(13), minus(2)), row(88, times(2), Hazard(9)),
        row(128, minus(12), Block(58, 24)), row(174, times(2), plus(15)),
        row(219, Hazard(27), Block(170, 35)), row(267, plus(18), times(2)),
        row(313, Block(310, 52), minus(62)), row(365, Hazard(75), times(2)),
        row(411, Block(545, 62), plus(32)), row(445, plus(60), minus(100)),
    ), 1800),
    Stage("零号核心", "守卫出现后，把编队对准路中央持续输出。", 545f, 21f, listOf(
        row(44, minus(2), plus(14)), row(88, times(2), Hazard(15)),
        row(132, plus(12), Block(90, 25)), row(175, times(2), minus(20)),
        row(220, Hazard(32), Block(181, 44)), row(265, times(2), plus(45)),
        row(314, Block(319, 52), minus(100)), row(358, Hazard(95), times(2)),
        row(410, Block(545, 65), Hazard(110)), row(459, plus(23), times(2)),
        row(508, Block(730, 75), minus(128)),
    ), 3100),
)
