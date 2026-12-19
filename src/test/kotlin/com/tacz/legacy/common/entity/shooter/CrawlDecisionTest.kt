package com.tacz.legacy.common.entity.shooter

import org.junit.Assert.*
import org.junit.Test

/**
 * [LivingEntityCrawl.crawlDecision] 纯判定回归：配置门、状态/移动/姿态排除、持枪/空手分支。
 */
class CrawlDecisionTest {

    @Test
    fun `disabled by config regardless of other conditions`() {
        assertFalse(
            LivingEntityCrawl.crawlDecision(
                enabled = false, withoutGun = true, isPlayer = true,
                invalidState = false, invalidMovement = false, incompatiblePose = false,
                heldCanCrawl = true,
            )
        )
    }

    @Test
    fun `invalid state blocks crawl`() {
        assertFalse(
            LivingEntityCrawl.crawlDecision(
                enabled = true, withoutGun = true, isPlayer = true,
                invalidState = true, invalidMovement = false, incompatiblePose = false,
                heldCanCrawl = true,
            )
        )
    }

    @Test
    fun `invalid movement blocks crawl`() {
        assertFalse(
            LivingEntityCrawl.crawlDecision(
                enabled = true, withoutGun = true, isPlayer = true,
                invalidState = false, invalidMovement = true, incompatiblePose = false,
                heldCanCrawl = true,
            )
        )
    }

    @Test
    fun `incompatible pose blocks crawl`() {
        assertFalse(
            LivingEntityCrawl.crawlDecision(
                enabled = true, withoutGun = true, isPlayer = true,
                invalidState = false, invalidMovement = false, incompatiblePose = true,
                heldCanCrawl = true,
            )
        )
    }

    @Test
    fun `held gun branches follow heldCanCrawl`() {
        assertTrue(
            LivingEntityCrawl.crawlDecision(
                enabled = true, withoutGun = false, isPlayer = true,
                invalidState = false, invalidMovement = false, incompatiblePose = false,
                heldCanCrawl = true,
            )
        )
        assertFalse(
            LivingEntityCrawl.crawlDecision(
                enabled = true, withoutGun = false, isPlayer = true,
                invalidState = false, invalidMovement = false, incompatiblePose = false,
                heldCanCrawl = false,
            )
        )
    }

    @Test
    fun `empty hand player follows withoutGun`() {
        assertTrue(
            LivingEntityCrawl.crawlDecision(
                enabled = true, withoutGun = true, isPlayer = true,
                invalidState = false, invalidMovement = false, incompatiblePose = false,
                heldCanCrawl = null,
            )
        )
        assertFalse(
            LivingEntityCrawl.crawlDecision(
                enabled = true, withoutGun = false, isPlayer = true,
                invalidState = false, invalidMovement = false, incompatiblePose = false,
                heldCanCrawl = null,
            )
        )
    }

    @Test
    fun `empty hand non-player cannot crawl even with withoutGun`() {
        assertFalse(
            LivingEntityCrawl.crawlDecision(
                enabled = true, withoutGun = true, isPlayer = false,
                invalidState = false, invalidMovement = false, incompatiblePose = false,
                heldCanCrawl = null,
            )
        )
    }
}
