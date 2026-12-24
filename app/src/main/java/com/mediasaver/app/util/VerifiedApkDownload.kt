package com.mediasaver.app.util

import android.content.Context
import com.mediasaver.app.core.packages.PackageBase
import com.mediasaver.app.database.models.GithubReleaseAsset
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Request
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

internal object VerifiedApkDownload {
    internal fun expectedDigest(value: String?): String? {
        val match = value?.let { Regex("^sha256:([0-9a-fA-F]{64})$").matchEntire(it) }
        return match?.groupValues?.get(1)?.lowercase()
    }

    internal fun matchesDigest(expected: String, actual: ByteArray): Boolean {
        val hex = actual.joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(hex.toByteArray(Charsets.US_ASCII), expected.toByteArray(Charsets.US_ASCII))
    }

    internal suspend fun copyAndVerify(input: InputStream, output: OutputStream, expected: String, total: Long, onProgress: (Long) -> Unit) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        var downloaded = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count == -1) break
            output.write(buffer, 0, count)
            digest.update(buffer, 0, count)
            downloaded += count
            if (total > 0) onProgress((downloaded * 100 / total).coerceIn(0, 100))
        }
        if (!matchesDigest(expected, digest.digest())) {
            throw SecurityException("Downloaded APK SHA-256 digest does not match release metadata")
        }
    }

    suspend fun download(context: Context, asset: GithubReleaseAsset, onProgress: (Long) -> Unit): File {
        val expected = expectedDigest(asset.digest)
            ?: throw IllegalStateException("Release asset does not provide a valid SHA-256 digest")
        val request = Request.Builder().url(asset.browser_download_url).build()
        val target = File.createTempFile("update-", ".apk", context.cacheDir)
        var completed = false
        try {
            PackageBase.sharedClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw java.io.IOException("Download failed: HTTP ${response.code}")
                val total = response.body.contentLength()
                response.body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        copyAndVerify(input, output, expected, total, onProgress)
                    }
                }
            }
            completed = true
            return target
        } finally {
            if (!completed) target.delete()
        }
    }
}
