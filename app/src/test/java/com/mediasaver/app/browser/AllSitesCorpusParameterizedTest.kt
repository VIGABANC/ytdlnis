package com.mediasaver.app.browser

import com.google.gson.JsonParser
import com.mediasaver.app.browser.resolve.ExtractorSupportRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File
import java.io.InputStreamReader

/**
 * Parameterized test suite generated from the exported yt-dlp `_TESTS` corpus
 * (`app/src/test/resources/ytdlp_test_corpus.json`), verifying that every sample
 * URL classifies as supported by [ExtractorSupportRegistry].
 */
@RunWith(Parameterized::class)
class AllSitesCorpusParameterizedTest(
    private val ie: String,
    private val url: String
) {

    @Test
    fun corpusUrlClassifiesAsSupported() {
        assertTrue(
            "Expected supported URL for extractor '$ie': $url",
            ExtractorSupportRegistry.isSupportedUrl(url)
        )
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}: {1}")
        fun data(): Collection<Array<Any>> {
            val stream = AllSitesCorpusParameterizedTest::class.java.classLoader
                ?.getResourceAsStream("ytdlp_test_corpus.json")
                ?: File("app/src/test/resources/ytdlp_test_corpus.json")
                    .takeIf { it.exists() }?.inputStream()
                ?: File("src/test/resources/ytdlp_test_corpus.json").inputStream()

            val root = stream.use {
                JsonParser.parseReader(InputStreamReader(it, Charsets.UTF_8)).asJsonObject
            }
            val tests = root.getAsJsonArray("tests")
            val params = ArrayList<Array<Any>>(tests.size())
            for (elem in tests) {
                val obj = elem.asJsonObject
                params.add(arrayOf(obj.get("ie").asString, obj.get("url").asString))
            }
            return params
        }
    }
}
