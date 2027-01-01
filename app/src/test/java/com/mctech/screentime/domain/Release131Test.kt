package com.mctech.screentime.domain

import com.mctech.screentime.core.norm
import com.mctech.screentime.data.AppJson
import com.mctech.screentime.data.AppRule
import com.mctech.screentime.data.AppSettings
import com.mctech.screentime.data.ChallengeConfig
import com.mctech.screentime.data.Difficulty
import com.mctech.screentime.data.SleepConfig
import com.mctech.screentime.data.TextLength
import com.mctech.screentime.ui.challenge.ChallengeStep
import com.mctech.screentime.ui.challenge.buildSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.3.1 behaviour */
class Release131Test {
    private val none = ChallengeConfig.NONE
    private val finalWait = ChallengeStep.WaitStep(5)
    private val fiveMath = none.copy(mathEnabled = true, mathDifficulty = Difficulty.HARD, mathCount = 5)

    private fun load(json: String) = AppJson.decodeFromString(AppSettings.serializer(), json).migrated()

    @Test
    fun protectionDefaultIsAFiveMinuteWait() {
        val p = AppSettings().protectionChallenge
        assertEquals(listOf(finalWait), buildSteps(p, hasBarcodes = false))
    }

    @Test
    fun untouchedOldDefaultsAreReplaced() {
        val math = """{"protectionChallenge":{"mathEnabled":true,"mathDifficulty":"HARD","mathCount":5},"extraTimeMinutes":30,"language":"en"}"""
        assertEquals(ChallengeConfig.PROTECTION_DEFAULT, load(math).protectionChallenge)
        val texts = """{"protectionChallenge":{"mathEnabled":false,"textEnabled":true,"textLength":"LONG","textCount":2}}"""
        assertEquals(ChallengeConfig.PROTECTION_DEFAULT, load(texts).protectionChallenge)
    }

    @Test
    fun ownProtectionChallengeIsKept() {
        val own = fiveMath.copy(mathCount = 6)
        assertEquals(own, AppSettings(protectionChallenge = own).migrated().protectionChallenge)
        // Chosen again after the update
        val later = AppSettings().migrated().copy(protectionChallenge = fiveMath)
        assertEquals(fiveMath, later.migrated().protectionChallenge)
    }

    @Test
    fun challengesRunInListOrder() {
        val all = ChallengeConfig(
            mathEnabled = true, textEnabled = true, textLength = TextLength.SHORT,
            stepsEnabled = true, barcodeEnabled = true, waitEnabled = true,
        )
        val order = buildSteps(all, hasBarcodes = true).map { it::class }
        assertEquals(
            listOf(
                ChallengeStep.WaitStep::class, ChallengeStep.TextStep::class, ChallengeStep.MathStep::class,
                ChallengeStep.WalkStep::class, ChallengeStep.BarcodeStep::class,
            ),
            order,
        )
    }

    @Test
    fun removalEndsWithAWait() {
        assertEquals(listOf(finalWait), buildSteps(none, hasBarcodes = false, removal = true))
        assertEquals(
            listOf(ChallengeStep.MathStep(Difficulty.HARD, 5), finalWait),
            buildSteps(fiveMath, hasBarcodes = false, removal = true),
        )
    }

    @Test
    fun missingBarcodeIsNotAFreePass() {
        val barcode = none.copy(barcodeEnabled = true)
        assertEquals(listOf(finalWait), buildSteps(barcode, hasBarcodes = false))
        assertEquals(listOf(ChallengeStep.BarcodeStep), buildSteps(barcode, hasBarcodes = true))
        assertTrue(barcode.usable(hasBarcodes = false).isEmpty)
    }

    @Test
    fun everyWayOfRemovingALimitCounts() {
        val old = AppRule("p", dailyLimitMin = 60)
        assertTrue(RuleEngine.removes(old, null))
        assertTrue(RuleEngine.removes(old, old.copy(enabled = false)))
        assertTrue(RuleEngine.removes(old, old.copy(dailyLimitMin = null)))
        assertFalse(RuleEngine.removes(old, old.copy(dailyLimitMin = 90)))
        assertFalse(RuleEngine.removes(old.copy(enabled = false), null))
        assertFalse(RuleEngine.removes(null, old))
    }

    @Test
    fun everyWayOfTurningSleepOffCounts() {
        val on = SleepConfig(enabled = true)
        assertTrue(on.copy(enabled = false).turnsOff(on))
        assertTrue(on.copy(ranges = emptyList()).turnsOff(on))
        assertTrue(on.copy(days = 0).turnsOff(on))
        assertTrue(on.copy(grayscale = false).turnsOff(on))
        assertFalse(on.copy(dimEnabled = true).turnsOff(on))
        assertFalse(on.copy(enabled = false).turnsOff(SleepConfig()))
    }

    @Test
    fun textMatchingIgnoresCaseAndAccents() {
        // Dotless and dotted i, written as code points
        assertEquals("i", "\u0131".norm())
        assertEquals("i", "\u0130".norm())
        assertEquals("cafe a", "CAF\u00C9\u00A0a".norm())
    }
}
