package com.mediasaver.app.browser.lifecycle

/**
 * State machine states for the browser page scanner.
 */
enum class ScanState {
    /** Initial state or awaiting navigation/user trigger. */
    IDLE,
    /** Active DOM scanning and candidate discovery in progress. */
    SCANNING,
    /** Initial discovery complete; waiting for quiet window before finalizing. */
    SETTLING,
    /** Scan session completed successfully within budget. Observers disconnected. */
    DONE,
    /** User cancelled (e.g. Stop pressed) or navigation occurred. */
    CANCELLED,
    /** Unrecoverable scan failure. */
    FAILED
}
