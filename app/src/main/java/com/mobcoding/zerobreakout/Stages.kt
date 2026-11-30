package com.mobcoding.zerobreakout

private const val LEFT = -.54f
private const val RIGHT = .54f
private const val ROW_INTERVAL = 2.2f

private fun recruit() = Gate(1)
private fun minus() = Gate(-1)
private fun damage(value: Int = 1) = Gate(value, GateStat.DAMAGE)
private fun rate(value: Int = 1) = Gate(value, GateStat.FIRE_RATE)
private fun range() = Gate(4, GateStat.RANGE)
private fun shield() = Gate(1, GateStat.SHIELD)
private fun pierce() = Gate(1, GateStat.PIERCE)
private fun burn() = Gate(1, GateStat.BURN)
private fun armor() = Gate(1, GateStat.ARMOR)
private fun reinforcement(hp: Int) = Block(hp, reinforces = true)
private fun row(left: Item, right: Item) = listOf(Obstacle(LEFT, left), Obstacle(RIGHT, right))

private fun stage(
    name: String, description: String, speed: Float,
    pureBossHealth: Int, bossHealth: Int, hardBossHealth: Int,
    rows: List<List<Obstacle>>, closePairAt: Int? = null,
): Stage {
    var distance = 0f
    val spawns = rows.mapIndexed { index, items ->
        distance += if (index == closePairAt) 18f else ROW_INTERVAL * speed
        Spawn(distance, items)
    }
    return Stage(name, description, distance + 25f, speed, spawns,
        bossHealth, pureBossHealth, hardBossHealth)
}

val stages = listOf(
    stage("断电高架", "每增加 1 架无人机，就会多 1 条弹道", 13f,
        pureBossHealth = 25, bossHealth = 188, hardBossHealth = 235, rows = listOf(
            row(recruit(), damage()),
            row(damage(), rate()),
            row(range(), shield()),
            row(reinforcement(7), minus()),
            row(Block(24), recruit()),
            row(rate(2), Hazard(2)),
            row(Hazard(1), recruit()),
        )),
    stage("回声货场", "灼伤让命中的目标持续掉血", 15f,
        pureBossHealth = 21, bossHealth = 346, hardBossHealth = 386, rows = listOf(
            row(damage(), recruit()),
            row(burn(), rate()),
            row(shield(), range()),
            row(recruit(), Block(12)),
            row(Hazard(2), reinforcement(10)),
            row(damage(2), minus()),
            row(Block(20), rate(2)),
            row(reinforcement(28), shield()),
            row(minus(), recruit()),
        )),
    stage("风暴天桥", "穿透可同时攻击前后排成一线的箱子", 17f,
        pureBossHealth = 19, bossHealth = 345, hardBossHealth = 420, closePairAt = 5, rows = listOf(
            row(recruit(), damage()),
            row(rate(), damage()),
            row(pierce(), range()),
            row(minus(), recruit()),
            row(reinforcement(12), shield()),
            row(Block(12), burn()),
            row(range(), recruit()),
            row(Hazard(2), damage(2)),
            row(burn(), minus()),
            row(rate(2), Block(35)),
            row(Hazard(1), recruit()),
        )),
    stage("黑潮码头", "击破救援舱，侦察犬会帮你标记目标", 19f,
        pureBossHealth = 17, bossHealth = 440, hardBossHealth = 510, rows = listOf(
            row(damage(), recruit()),
            row(damage(), rate()),
            row(range(), pierce()),
            row(recruit(), minus()),
            row(shield(), armor()),
            row(burn(), reinforcement(14)),
            row(RescuePod(19), rate()),
            row(damage(2), Hazard(2)),
            row(Block(37), recruit()),
            row(range(), pierce()),
            row(Hazard(2), rate(2)),
            row(reinforcement(39), shield()),
            row(burn(), minus()),
        )),
    stage("零号核心", "沿路强化子弹，关底对准中线", 21f,
        pureBossHealth = 16, bossHealth = 475, hardBossHealth = 550, closePairAt = 10, rows = listOf(
            row(recruit(), damage()),
            row(damage(), rate()),
            row(shield(), range()),
            row(minus(), recruit()),
            row(pierce(), Hazard(2)),
            row(reinforcement(17), burn()),
            row(range(), armor()),
            row(RescuePod(23), rate()),
            row(damage(2), rate()),
            row(Hazard(2), Block(39)),
            row(pierce(), reinforcement(40)),
            row(burn(), minus()),
            row(rate(2), Block(58)),
            row(armor(), damage()),
            row(Hazard(3), recruit()),
        )),
)
