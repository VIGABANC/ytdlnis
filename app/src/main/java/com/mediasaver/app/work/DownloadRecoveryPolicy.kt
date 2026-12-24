package com.mediasaver.app.work

object DownloadRecoveryPolicy {
    fun statusAfterProcessDeath(status: String): String =
        if (status == "Active") "Queued" else status
}
