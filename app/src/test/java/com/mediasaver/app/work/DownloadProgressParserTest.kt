package com.mediasaver.app.work

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadProgressParserTest {
    @Test
    fun parsesPercentSizeSpeedAndEtaFromYtDlpOutput() {
        val progress = DownloadProgressParser.parse(
            "[download]  45.0% of 27.00MiB at 3.20MiB/s ETA 00:05"
        )

        assertEquals(45, progress?.percent)
        assertEquals(12_740_198L, progress?.downloadedBytes)
        assertEquals(28_311_552L, progress?.totalBytes)
        assertEquals(3_355_443L, progress?.bytesPerSecond)
        assertEquals(5L, progress?.etaSeconds)
    }
}
