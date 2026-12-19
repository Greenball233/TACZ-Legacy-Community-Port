package com.tacz.legacy.common.config

/**
 * 服务端权威配置在客户端的快照（1.12 Forge 没有登录自动同步 config 的机制）。
 *
 * 单人/局域网同 JVM 时由客户端世界加载直接 [copyFromLocalServer] 填本地值；
 * 专用服由 [com.tacz.legacy.common.network.message.event.ServerMessageSyncConfig] 登录下发。
 * 客户端行为一律读本 holder；服务端读 [LegacyConfigManager.server]。
 *
 * 当前只承载 crawl（趴下）相关项；后续需要同步到客户端的服务端配置再往这里追加。
 */
public object SyncedConfigHolder {
    @JvmField public var enableCrawl: Boolean = true
    @JvmField public var enableCrawlWithoutGun: Boolean = true
    @JvmField public var crawlMaxUpAngle: Double = 45.0
    @JvmField public var crawlMaxDownAngle: Double = 30.0

    /** 是否已拿到权威值（单人本地拷贝或专用服同步包）。未拿到前消费方按默认值行为。 */
    @JvmField public var populated: Boolean = false

    @JvmStatic
    public fun copyFromLocalServer() {
        val s = LegacyConfigManager.server
        enableCrawl = s.enableCrawl
        enableCrawlWithoutGun = s.enableCrawlWithoutGun
        crawlMaxUpAngle = s.crawlMaxUpAngle
        crawlMaxDownAngle = s.crawlMaxDownAngle
        populated = true
    }
}
