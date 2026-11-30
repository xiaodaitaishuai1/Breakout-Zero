package com.mobcoding.zerobreakout

private const val LEFT = -.54f
private const val RIGHT = .54f
private const val ROW_INTERVAL = 2.2f

private fun plus(value: Int) = Gate(GateOp.ADD, value)
private fun times(value: Int) = Gate(GateOp.MULTIPLY, value)
private fun minus(value: Int) = Gate(GateOp.SUBTRACT, value)
private fun damage(value: Int) = Gate(GateOp.ADD, value, GateStat.DAMAGE)
private fun rate(value: Int) = Gate(GateOp.ADD, value, GateStat.FIRE_RATE)
private fun range() = Gate(GateOp.ADD, 4, GateStat.RANGE)
private fun shield() = Gate(GateOp.ADD, 1, GateStat.SHIELD)
private fun projectiles() = Gate(GateOp.ADD, 1, GateStat.PROJECTILES)
private fun row(left: Item, right: Item) = listOf(Obstacle(LEFT, left), Obstacle(RIGHT, right))

private fun stage(
    name: String, description: String, speed: Float,
    pureBossHealth: Int, bossHealth: Int, hardBossHealth: Int,
    rows: List<List<Obstacle>>,
): Stage {
    val spawns = rows.mapIndexed { index, items -> Spawn((index + 1) * ROW_INTERVAL * speed, items) }
    return Stage(name, description, spawns.last().at + 25f, speed, spawns,
        bossHealth, pureBossHealth, hardBossHealth)
}

val stages = listOf(
    stage("断电高架", "左右拖动，先通过人数门扩编", 13f,
        pureBossHealth = 25, bossHealth = 275, hardBossHealth = 345, rows = listOf(
            row(plus(2), plus(1)),
            row(damage(1), rate(1)),
            row(range(), shield()),
            row(Block(16, 4), minus(2)),
            row(Hazard(4), times(2)),
            row(projectiles(), times(2)),
            row(Hazard(6), plus(3)),
        )),
    stage("回声货场", "提前对准补给箱，击碎后获得增援", 15f,
        pureBossHealth = 22, bossHealth = 625, hardBossHealth = 750, rows = listOf(
            row(plus(1), plus(2)),
            row(damage(1), rate(1)),
            row(plus(4), Block(19, 4)),
            row(range(), shield()),
            row(Hazard(5), Block(31, 6)),
            row(times(2), minus(4)),
            row(projectiles(), damage(2)),
            row(Block(85, 7), rate(2)),
            row(plus(4), minus(8)),
        )),
    stage("风暴天桥", "攻速配合弹道，一轮发射多枚子弹", 17f,
        pureBossHealth = 19, bossHealth = 1150, hardBossHealth = 1300, rows = listOf(
            row(plus(2), plus(1)),
            row(damage(2), rate(1)),
            row(Hazard(3), plus(5)),
            row(range(), shield()),
            row(minus(5), Block(36, 7)),
            row(damage(2), projectiles()),
            row(Block(68, 7), Hazard(8)),
            row(times(2), minus(8)),
            row(Hazard(12), rate(2)),
            row(damage(3), Block(162, 10)),
            row(minus(18), plus(5)),
        )),
    stage("黑潮码头", "强化射程，提前击破高耐久补给箱", 19f,
        pureBossHealth = 17, bossHealth = 2050, hardBossHealth = 2300, rows = listOf(
            row(plus(1), plus(2)),
            row(rate(1), damage(2)),
            row(plus(6), Hazard(4)),
            row(shield(), range()),
            row(Block(34, 8), minus(5)),
            row(Hazard(8), projectiles()),
            row(damage(2), Block(74, 9)),
            row(times(2), minus(10)),
            row(rate(2), Block(180, 13)),
            row(Hazard(18), damage(3)),
            row(Block(245, 14), projectiles()),
            row(Block(245, 15), Block(235, 9)),
            row(plus(6), Hazard(24)),
        )),
    stage("零号核心", "带足增援和火力，关底对准中线", 21f,
        pureBossHealth = 16, bossHealth = 3050, hardBossHealth = 3450, rows = listOf(
            row(plus(2), plus(1)),
            row(damage(2), rate(1)),
            row(plus(7), Hazard(6)),
            row(shield(), range()),
            row(minus(6), Block(41, 10)),
            row(projectiles(), damage(2)),
            row(Hazard(12), Block(99, 11)),
            row(rate(2), Block(160, 13)),
            row(minus(15), times(2)),
            row(Hazard(20), range()),
            row(projectiles(), Block(275, 15)),
            row(Block(283, 16), minus(25)),
            row(Block(330, 18), damage(4)),
            row(rate(2), Hazard(36)),
            row(minus(30), plus(8)),
        )),
)
