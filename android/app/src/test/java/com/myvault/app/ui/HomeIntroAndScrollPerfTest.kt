package com.myvault.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeIntroAndScrollPerfTest {

    @Test
    fun cardsBeyondStaggerCapStartImmediatelyVisible() {
        for (index in HOME_INTRO_STAGGER_LIMIT until HOME_INTRO_STAGGER_LIMIT + 10) {
            assertEquals(1f, computeIntroCardProgress(0f, index), 0.0001f)
            assertEquals(1f, computeIntroCardProgress(0.5f, index), 0.0001f)
            assertEquals(1f, computeIntroCardProgress(1f, index), 0.0001f)
        }
    }

    @Test
    fun firstSixCardsStaggerMonotonicallyAndFinishAtOne() {
        for (index in 0 until HOME_INTRO_STAGGER_LIMIT) {
            val start = computeIntroCardProgress(0f, index)
            val mid = computeIntroCardProgress(0.5f, index)
            val end = computeIntroCardProgress(1f, index)
            assertEquals(0f, start, 0.0001f)
            assertTrue("Mid progress should be in [0, 1] for index $index", mid in 0f..1f)
            assertEquals(1f, end, 0.0001f)
        }
        // Earlier cards lead later cards mid-transition.
        assertTrue(computeIntroCardProgress(0.35f, 0) > computeIntroCardProgress(0.35f, 4))
    }

    @Test
    fun completedIntroReturnsFullVisibilityForAllCards() {
        for (index in 0..12) {
            assertEquals(1f, computeIntroCardProgress(1f, index), 0.0001f)
        }
    }
}
