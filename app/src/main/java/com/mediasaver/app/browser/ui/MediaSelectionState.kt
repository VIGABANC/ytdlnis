package com.mediasaver.app.browser.ui

/** Selection remains independent from rows appended after a Select All action. */
internal class MediaSelectionState {
    private val keys = linkedSetOf<String>()

    fun retain(validKeys: Set<String>) { keys.retainAll(validKeys) }
    fun selectAll(currentKeys: Collection<String>) {
        keys.clear()
        keys.addAll(currentKeys)
    }
    fun clear() = keys.clear()
    fun toggle(key: String) {
        if (!keys.add(key)) keys.remove(key)
    }
    fun contains(key: String): Boolean = key in keys
    fun countIn(currentKeys: Collection<String>): Int = currentKeys.count { it in keys }
}
