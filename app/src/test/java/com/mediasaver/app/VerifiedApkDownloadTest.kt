package com.mediasaver.app

import com.mediasaver.app.util.VerifiedApkDownload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.security.MessageDigest
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking

class VerifiedApkDownloadTest {
    @Test fun acceptsOnlyCompleteSha256Digests() {
        val hex = "aB".repeat(32)
        assertEquals(hex.lowercase(), VerifiedApkDownload.expectedDigest("sha256:$hex"))
        listOf(null, "", "sha256:abc", "md5:${"a".repeat(64)}", "sha256:${"z".repeat(64)}").forEach {
            assertNull(VerifiedApkDownload.expectedDigest(it))
        }
    }

    @Test fun rejectsModifiedBytes() {
        val sha = MessageDigest.getInstance("SHA-256")
        val expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertTrue(VerifiedApkDownload.matchesDigest(expected, sha.digest("abc".toByteArray())))
        assertFalse(VerifiedApkDownload.matchesDigest(expected, sha.digest("abd".toByteArray())))
    }

    @Test fun verifiesTheStreamAndRejectsTampering() = runBlocking {
        val expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        val output = ByteArrayOutputStream()
        val progress = mutableListOf<Long>()
        VerifiedApkDownload.copyAndVerify("abc".byteInputStream(), output, expected, 3) { progress.add(it) }
        assertEquals("abc", output.toString("UTF-8"))
        assertEquals(listOf(100L), progress)
        try {
            VerifiedApkDownload.copyAndVerify("abd".byteInputStream(), ByteArrayOutputStream(), expected, -1) { }
            org.junit.Assert.fail("Expected digest mismatch")
        } catch (_: SecurityException) { }
    }
}
