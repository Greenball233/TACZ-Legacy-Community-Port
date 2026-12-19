package com.tacz.legacy.client.event

import org.junit.Assert.*
import org.junit.Test

/**
 * [crawlInputAction] 纯输入判定回归：未允许时只在按住模式且正趴着站起，避免发包 spam。
 */
class CrawlInputActionTest {

    @Test
    fun `not allowed - hold mode and crawling stands once`() {
        assertEquals(
            CrawlInputAction.STAND,
            crawlInputAction(holdToCrawl = true, keyDown = true, pressedCount = 0, crawling = true, crawlAllowed = false),
        )
    }

    @Test
    fun `not allowed - everything else is noop`() {
        assertEquals(
            CrawlInputAction.NONE,
            crawlInputAction(holdToCrawl = true, keyDown = true, pressedCount = 0, crawling = false, crawlAllowed = false),
        )
        assertEquals(
            CrawlInputAction.NONE,
            crawlInputAction(holdToCrawl = false, keyDown = false, pressedCount = 2, crawling = false, crawlAllowed = false),
        )
    }

    @Test
    fun `toggle mode - edge press toggles`() {
        assertEquals(
            CrawlInputAction.TOGGLE,
            crawlInputAction(holdToCrawl = false, keyDown = false, pressedCount = 1, crawling = false, crawlAllowed = true),
        )
        assertEquals(
            CrawlInputAction.NONE,
            crawlInputAction(holdToCrawl = false, keyDown = false, pressedCount = 0, crawling = false, crawlAllowed = true),
        )
    }

    @Test
    fun `hold mode - toggles only when expectation differs from current`() {
        // 想趴下（按住）但当前站着 → 翻转
        assertEquals(
            CrawlInputAction.TOGGLE,
            crawlInputAction(holdToCrawl = true, keyDown = true, pressedCount = 0, crawling = false, crawlAllowed = true),
        )
        // 想站起（松开）但当前趴着 → 翻转
        assertEquals(
            CrawlInputAction.TOGGLE,
            crawlInputAction(holdToCrawl = true, keyDown = false, pressedCount = 0, crawling = true, crawlAllowed = true),
        )
        // 期望与当前一致 → 不动
        assertEquals(
            CrawlInputAction.NONE,
            crawlInputAction(holdToCrawl = true, keyDown = true, pressedCount = 0, crawling = true, crawlAllowed = true),
        )
        assertEquals(
            CrawlInputAction.NONE,
            crawlInputAction(holdToCrawl = true, keyDown = false, pressedCount = 0, crawling = false, crawlAllowed = true),
        )
    }
}
