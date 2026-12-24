package com.mediasaver.app.browser.ui

internal data class BatchConversionPartition<T>(
    val converted: List<Pair<String, T>>,
    val failures: List<Pair<String, String>>
)

internal fun <T> partitionBatchConversions(
    results: List<Pair<String, Result<T>>>
): BatchConversionPartition<T> {
    val converted = mutableListOf<Pair<String, T>>()
    val failures = mutableListOf<Pair<String, String>>()
    results.forEach { (key, result) ->
        result.fold(
            onSuccess = { converted += key to it },
            onFailure = { failures += key to (it.message ?: "Conversion failed") }
        )
    }
    return BatchConversionPartition(converted, failures)
}
