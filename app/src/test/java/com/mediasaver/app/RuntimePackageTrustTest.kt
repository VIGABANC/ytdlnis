package com.mediasaver.app

import com.mediasaver.app.core.packages.RuntimePackageTrust
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimePackageTrustTest {
    @Test fun backupCannotImportRuntimeTrustKeys() {
        assertTrue(RuntimePackageTrust.isTrustPreferenceKey("verified_runtime_signer_com.mediasaver.app.ffmpeg"))
        assertTrue(RuntimePackageTrust.isTrustPreferenceKey("verified_runtime_signers_com.mediasaver.app.ffmpeg"))
        assertFalse(RuntimePackageTrust.isTrustPreferenceKey("download_path"))
    }
}
