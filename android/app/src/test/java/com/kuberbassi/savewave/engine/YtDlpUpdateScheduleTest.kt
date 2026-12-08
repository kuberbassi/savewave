package com.kuberbassi.savewave.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpUpdateScheduleTest {
    @Test fun checksFirstRunAndWhenForced() {
        assertTrue(ytdlpCheckDue(0L, 1_000L, false))
        assertTrue(ytdlpCheckDue(1_000L, 1_001L, true))
    }

    @Test fun checksAfterADayOrClockRollback() {
        assertFalse(ytdlpCheckDue(1_000L, 86_400_999L, false))
        assertTrue(ytdlpCheckDue(1_000L, 86_401_000L, false))
        assertTrue(ytdlpCheckDue(2_000L, 1_000L, false))
    }
}
