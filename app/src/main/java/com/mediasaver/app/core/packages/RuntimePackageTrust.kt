package com.mediasaver.app.core.packages

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.preference.PreferenceManager
import java.io.File
import java.security.MessageDigest

/** Trusts only runtime APK signers obtained from a digest-verified release download. */
internal object RuntimePackageTrust {
    private fun key(packageName: String) = "verified_runtime_signer_$packageName"
    private fun signerSetKey(packageName: String) = "verified_runtime_signers_$packageName"
    fun isTrustPreferenceKey(key: String): Boolean =
        key.startsWith("verified_runtime_signer_") || key.startsWith("verified_runtime_signers_")

    private fun signerDigest(info: PackageInfo?): String? {
        val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info?.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info?.signatures
        } ?: return null
        if (signers.size != 1) return null
        return MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    private fun installedInfo(context: Context, packageName: String): PackageInfo? =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(
                    packageName,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
                    else PackageManager.GET_SIGNATURES
                )
            }
        }.getOrNull()

    fun isTrustedInstalled(context: Context, packageName: String): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val expected = prefs.getStringSet(signerSetKey(packageName), emptySet()).orEmpty() +
            listOfNotNull(prefs.getString(key(packageName), null))
        if (expected.isEmpty()) return false
        val actual = signerDigest(installedInfo(context, packageName)) ?: return false
        return expected.any { MessageDigest.isEqual(it.toByteArray(), actual.toByteArray()) }
    }

    fun recordVerifiedApk(context: Context, packageName: String, apk: File) {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageArchiveInfo(
                apk.absolutePath, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(
                apk.absolutePath,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
                else PackageManager.GET_SIGNATURES
            )
        }
        if (info?.packageName != packageName) throw SecurityException("Runtime APK package name mismatch")
        val digest = signerDigest(info) ?: throw SecurityException("Runtime APK signer unavailable")
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val trusted = prefs.getStringSet(signerSetKey(packageName), emptySet()).orEmpty().toMutableSet()
        prefs.getString(key(packageName), null)?.let(trusted::add)
        trusted.add(digest)
        val saved = prefs.edit().putStringSet(signerSetKey(packageName), trusted).remove(key(packageName)).commit()
        if (!saved) throw IllegalStateException("Could not save runtime APK signer")
    }
}
