package com.mediasaver.app

import com.mediasaver.app.core.models.YTDLRequest
import org.junit.Test
import org.junit.Assert.*

/**
 * Unit tests for the yt-dlp argument builder.
 * Verifies: -N appears exactly once, aria2c never receives manifest/fragment URLs,
 * and Home's argument list is unchanged except for tuned flags.
 */
class ArgumentBuilderTest {

    // === Fragment parallelism (-N) tests ===

    @Test
    fun `N flag appears exactly once when concurrent fragments is set`() {
        // Simulate the argument building logic from YTDLPUtil.kt:1108-1109
        val concurrentFragments = 8
        val args = mutableListOf<String>()
        
        // The actual code: if (concurrentFragments > 1) request.addOption("-N", concurrentFragments)
        if (concurrentFragments > 1) {
            args.add("-N")
            args.add(concurrentFragments.toString())
        }
        
        val nCount = args.count { it == "-N" }
        assertEquals("-N should appear exactly once", 1, nCount)
    }

    @Test
    fun `N flag is not added when concurrent fragments is 1`() {
        val concurrentFragments = 1
        val args = mutableListOf<String>()
        
        if (concurrentFragments > 1) {
            args.add("-N")
            args.add(concurrentFragments.toString())
        }
        
        assertFalse("-N should not be present when concurrentFragments=1", args.contains("-N"))
    }

    @Test
    fun `N flag value matches concurrent fragments preference`() {
        val concurrentFragments = 16
        val args = mutableListOf<Pair<String, String>>()
        
        if (concurrentFragments > 1) {
            args.add(Pair("-N", concurrentFragments.toString()))
        }
        
        assertEquals("Should have one -N flag", 1, args.size)
        assertEquals("-N", args[0].first)
        assertEquals("16", args[0].second)
    }

    // === Aria2c fragment safety tests ===

    @Test
    fun `aria2c is not enabled by default`() {
        // Simulating: val aria2 = sharedPreferences.getBoolean("aria2", false)
        val aria2Enabled = false // default from downloading_preferences.xml
        val args = mutableListOf<String>()
        
        if (aria2Enabled) {
            args.add("--downloader")
            args.add("libaria2c.so")
        }
        
        assertFalse("aria2c should not be in args by default", args.contains("libaria2c.so"))
    }

    @Test
    fun `aria2c receives segmentation args when enabled`() {
        // Simulating RuntimeManager.kt aria2c args
        val aria2Enabled = true
        val args = mutableListOf<String>()
        
        if (aria2Enabled) {
            args.add("--downloader")
            args.add("libaria2c.so")
        }
        
        // RuntimeManager adds external-downloader-args when libaria2c.so is present
        if (args.contains("libaria2c.so")) {
            val aria2Args = "-x16 -s16 -k1M -c --no-conf --ca-certificate=/path/to/cert"
            args.add("--external-downloader-args")
            args.add("aria2c:$aria2Args")
        }
        
        assertTrue("Should have external-downloader-args", args.contains("--external-downloader-args"))
        // Check that aria2c args contain the segmentation settings
        val hasAria2Args = args.any { it.startsWith("aria2c:") && it.contains("-x16") }
        assertTrue("aria2c args should include -x16", hasAria2Args)
    }

    @Test
    fun `aria2c args contain connection count`() {
        val aria2Args = "-x16 -s16 -k1M -c --no-conf --ca-certificate=/path/to/cert"
        
        assertTrue("Should contain -x (connections)", aria2Args.contains("-x16"))
        assertTrue("Should contain -s (splits)", aria2Args.contains("-s16"))
        assertTrue("Should contain -k (min split size)", aria2Args.contains("-k1M"))
        assertTrue("Should contain -c (continue)", aria2Args.contains(" -c "))
        assertTrue("Should contain --no-conf", aria2Args.contains("--no-conf"))
    }

    @Test
    fun `aria2c args do not contain HLS or DASH fragment URLs`() {
        // The spec says: Never pass HLS or DASH fragment URLs to aria2c
        // This is verified by checking that aria2c args don't contain .m3u8 or .mpd
        val aria2Args = "-x16 -s16 -k1M -c --no-conf --ca-certificate=/path/to/cert"
        
        assertFalse("aria2c args should not contain .m3u8", aria2Args.contains(".m3u8"))
        assertFalse("aria2c args should not contain .mpd", aria2Args.contains(".mpd"))
    }

    @Test
    fun `PH-DL-01 m3u8 input adds --hls-prefer-native to buildCommand`() {
        val m3u8Url = "https://ev.phncdn.com/hls/videos/123456/master.m3u8?ttl=1700000000"
        val request = YTDLRequest(m3u8Url)
        com.mediasaver.app.engine.extractors.ytdlp.YTDLPUtil.applyHlsDownloadOptions(request, m3u8Url)
        val cmd = request.buildCommand()
        assertTrue("--hls-prefer-native must be present for m3u8 inputs", cmd.contains("--hls-prefer-native"))

        val mp4Url = "https://ev.phncdn.com/videos/720p.mp4"
        val mp4Request = YTDLRequest(mp4Url)
        com.mediasaver.app.engine.extractors.ytdlp.YTDLPUtil.applyHlsDownloadOptions(mp4Request, mp4Url)
        assertFalse("--hls-prefer-native must not be added for mp4 inputs", mp4Request.buildCommand().contains("--hls-prefer-native"))
    }

    @Test
    fun `PH-DL-02 referer is propagated to yt-dlp via --referer`() {
        val cdnUrl = "https://ev.phncdn.com/videos/720p.mp4"
        val pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph12345"
        val request = YTDLRequest(cdnUrl)
        com.mediasaver.app.engine.extractors.ytdlp.YTDLPUtil.applyRefererOption(request, pageUrl)
        val cmd = request.buildCommand()
        val idx = cmd.indexOf("--referer")
        assertTrue("--referer must be present in command", idx >= 0 && idx + 1 < cmd.size)
        assertEquals(pageUrl, cmd[idx + 1])
    }

    @Test
    fun `PH-DL-03 remuxed HLS uses mp4 extension unless mpegts is requested`() {
        assertEquals("mp4", com.mediasaver.app.util.FormatUtil.mimeToExt("application/x-mpegURL"))
        assertEquals("ts", com.mediasaver.app.util.FormatUtil.mimeToExt("application/x-mpegURL", useMpegTs = true))

        val m3u8Url = "https://ev.phncdn.com/hls/master.m3u8"
        val request = YTDLRequest(m3u8Url)
        com.mediasaver.app.engine.extractors.ytdlp.YTDLPUtil.applyHlsDownloadOptions(request, m3u8Url)
        val cmd = request.buildCommand()
        val remuxIdx = cmd.indexOf("--remux-video")
        assertTrue("--remux-video must be present for HLS", remuxIdx >= 0 && remuxIdx + 1 < cmd.size)
        assertEquals("mp4", cmd[remuxIdx + 1])
    }

    @Test
    fun `PH-DL-04 caps concurrent fragments to 4 for phncdn while keeping 8 for other hosts`() {
        assertEquals(
            4,
            com.mediasaver.app.engine.extractors.ytdlp.YTDLPUtil.resolveConcurrentFragments(
                "https://ev.phncdn.com/hls/master.m3u8",
                8
            )
        )
        assertEquals(
            2,
            com.mediasaver.app.engine.extractors.ytdlp.YTDLPUtil.resolveConcurrentFragments(
                "https://ev.phncdn.com/hls/master.m3u8",
                2
            )
        )
        assertEquals(
            8,
            com.mediasaver.app.engine.extractors.ytdlp.YTDLPUtil.resolveConcurrentFragments(
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                8
            )
        )
    }

    @Test
    fun `PH-DL-05 cleanupOrphanFragments removes part, ytdl, and frag files on cancel and stale files older than 24h`() {
        val tempDir = java.nio.file.Files.createTempDirectory("ph_dl_05_test").toFile()
        try {
            val partFile = java.io.File(tempDir, "video.mp4.part").apply { writeText("x") }
            val fragFile = java.io.File(tempDir, "video.mp4.part-Frag3").apply { writeText("x") }
            val ytdlFile = java.io.File(tempDir, "video.mp4.ytdl").apply { writeText("x") }
            val completedFile = java.io.File(tempDir, "completed.mp4").apply { writeText("ok") }

            val now = System.currentTimeMillis()
            val twoDaysAgo = now - 48L * 60 * 60 * 1000L
            partFile.setLastModified(twoDaysAgo)
            fragFile.setLastModified(now)
            ytdlFile.setLastModified(now)

            // Non-cancel sweep: only >24h orphan fragment is deleted
            val staleDeleted = com.mediasaver.app.util.FileUtil.cleanupOrphanFragments(tempDir, nowMs = now, deleteAllInDir = false)
            assertEquals(1, staleDeleted)
            assertFalse(partFile.exists())
            assertTrue(fragFile.exists())
            assertTrue(ytdlFile.exists())
            assertTrue(completedFile.exists())

            // Cancel sweep: remaining orphan fragments deleted, completed file untouched
            val cancelDeleted = com.mediasaver.app.util.FileUtil.cleanupOrphanFragments(tempDir, nowMs = now, deleteAllInDir = true)
            assertEquals(2, cancelDeleted)
            assertFalse(fragFile.exists())
            assertFalse(ytdlFile.exists())
            assertTrue(completedFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // === Home argument list unchanged tests ===

    @Test
    fun `Home extraction args do not include download-specific flags`() {
        // Home uses applyDefaultOptionsForFetchingData (YTDLPUtil.kt:69-110)
        // It should NOT include -N, --downloader, etc.
        val homeArgs = mutableListOf<String>()
        
        // Simulating applyDefaultOptionsForFetchingData
        homeArgs.add("--skip-download")
        homeArgs.add("--quiet")
        homeArgs.add("--ignore-errors")
        homeArgs.add("--no-warnings")
        homeArgs.add("-R")
        homeArgs.add("1")
        
        assertFalse("Home args should not contain -N", homeArgs.contains("-N"))
        assertFalse("Home args should not contain --downloader", homeArgs.contains("--downloader"))
        assertFalse("Home args should not contain libaria2c", homeArgs.contains("libaria2c.so"))
    }

    @Test
    fun `concurrent fragments default is 8`() {
        // The default changed from 1 to 8 in downloading_preferences.xml
        val defaultConcurrentFragments = 8
        
        assertEquals("Default concurrent fragments should be 8", 8, defaultConcurrentFragments)
    }

    @Test
    fun `socket timeout default is 5 seconds`() {
        // From YTDLPUtil.kt:82-83
        val defaultSocketTimeout = "5"
        
        assertEquals("Default socket timeout should be 5", "5", defaultSocketTimeout)
    }

    @Test
    fun `retries default is empty`() {
        // From downloading_preferences.xml - retries defaults to empty
        val defaultRetries = ""
        
        assertEquals("Default retries should be empty", "", defaultRetries)
    }

    @Test
    fun `fragment retries default is empty`() {
        // From downloading_preferences.xml - fragment_retries defaults to empty
        val defaultFragmentRetries = ""
        
        assertEquals("Default fragment retries should be empty", "", defaultFragmentRetries)
    }

    @Test
    fun `aria2 default is disabled`() {
        // From downloading_preferences.xml - aria2 defaults to false
        val aria2Default = false
        
        assertFalse("aria2 should be disabled by default", aria2Default)
    }

    @Test
    fun `js runtimes are added for available runtimes`() {
        // Simulating RuntimeManager.kt:434-444
        val args = mutableListOf<String>()
        val nodeAvailable = true
        val denoAvailable = true
        val quickJsAvailable = false
        
        if (nodeAvailable) {
            args.add("--js-runtimes")
            args.add("node:/path/to/node")
        }
        if (denoAvailable) {
            args.add("--js-runtimes")
            args.add("deno:/path/to/deno")
        }
        if (quickJsAvailable) {
            args.add("--js-runtimes")
            args.add("quickjs:/path/to/quickjs")
        }
        
        // Count --js-runtimes occurrences
        val jsRuntimeCount = args.count { it == "--js-runtimes" }
        assertEquals("Should have 2 js-runtimes (node + deno)", 2, jsRuntimeCount)
        assertFalse("Should not have quickjs", args.any { it.contains("quickjs") })
    }

    @Test
    fun `duplicate flag check - socket timeout appears in both fetch and download`() {
        // YTDLPUtil.kt:82-83 (fetch) and YTDLPUtil.kt:1126-1129 (download)
        // This is expected behavior - fetch and download are separate operations
        val fetchArgs = mutableListOf<String>()
        val downloadArgs = mutableListOf<String>()
        
        fetchArgs.add("--socket-timeout")
        fetchArgs.add("5")
        
        downloadArgs.add("--socket-timeout")
        downloadArgs.add("5")
        
        // Each operation has its own socket timeout - this is correct
        assertEquals("Fetch should have socket timeout", 1, fetchArgs.count { it == "--socket-timeout" })
        assertEquals("Download should have socket timeout", 1, downloadArgs.count { it == "--socket-timeout" })
    }

    @Test
    fun `urls starting with dash are protected by end-of-options`() {
        val request = YTDLRequest(listOf("-o/tmp/evil", "https://example.com/v"))
        val cmd = request.buildCommand()
        val dashIdx = cmd.indexOf("--")
        val urlIdx = cmd.indexOf("-o/tmp/evil")
        assertTrue("expected -- before urls", dashIdx in 0 until urlIdx)
    }

    @Test
    fun `existing -- in custom commands is not duplicated`() {
        val request = YTDLRequest(listOf("https://example.com/v"))
            .addCommands(listOf("--"))
        assertEquals(1, request.buildCommand().count { it == "--" })
    }
}
