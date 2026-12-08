package com.mediasaver.app.browser.resolve

import android.content.Context
import com.google.gson.JsonParser
import com.mediasaver.app.browser.detection.PageContextClassifier
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.StreamingService
import java.io.File
import java.io.InputStreamReader
import java.util.regex.Pattern

/**
 * Determines whether a URL is supported by either of the app's two extraction engines:
 * 1. NewPipeExtractor services ([NewPipe.getServiceByUrl])
 * 2. yt-dlp extractors (compiled from bundled `assets/ytdlp_extractors.json` `_VALID_URL` patterns,
 *    excluding `generic`).
 *
 * No hard-coded host list is used. Both Home and Browser share this classification.
 */
object ExtractorSupportRegistry {

    enum class Engine {
        NEWPIPE,
        YTDLP
    }

    data class MatchResult(
        val engine: Engine,
        val extractorName: String,
        val isListing: Boolean
    )

    private data class CompiledExtractor(
        val name: String,
        val pattern: Pattern
    )

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cachedExtractors: List<CompiledExtractor>? = null

    @Volatile
    private var failedPatternCount: Int = 0

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun getLoadedExtractorCount(): Int = getExtractors().size

    fun getFailedPatternCount(): Int {
        getExtractors()
        return failedPatternCount
    }

    /**
     * Returns a [MatchResult] if [url] is accepted by a NewPipe service or a yt-dlp extractor,
     * or `null` if neither engine matches it.
     */
    fun matchUrl(url: String): MatchResult? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }

        // 1. Check NewPipeExtractor services
        val newPipeService = runCatching { NewPipe.getServiceByUrl(trimmed) }.getOrNull()
        if (newPipeService != null) {
            val linkType = runCatching { newPipeService.getLinkTypeByUrl(trimmed) }
                .getOrDefault(StreamingService.LinkType.NONE)
            if (linkType != StreamingService.LinkType.NONE) {
                val isListing = linkType == StreamingService.LinkType.CHANNEL ||
                    linkType == StreamingService.LinkType.PLAYLIST ||
                    PageContextClassifier.classify(trimmed) == PageContextClassifier.PageType.LISTING
                return MatchResult(
                    engine = Engine.NEWPIPE,
                    extractorName = newPipeService.serviceInfo.name,
                    isListing = isListing
                )
            }
        }

        // 2. Check yt-dlp extractors (_VALID_URL patterns, excluding generic)
        for (extractor in getExtractors()) {
            if (extractor.pattern.matcher(trimmed).find()) {
                val pageType = PageContextClassifier.classify(trimmed)
                val isListing = pageType == PageContextClassifier.PageType.LISTING ||
                    extractor.name.contains(":tab", ignoreCase = true) ||
                    extractor.name.contains(":user", ignoreCase = true) ||
                    extractor.name.contains(":playlist", ignoreCase = true) ||
                    extractor.name.contains(":search", ignoreCase = true) ||
                    extractor.name.contains(":channel", ignoreCase = true)
                return MatchResult(
                    engine = Engine.YTDLP,
                    extractorName = extractor.name,
                    isListing = isListing
                )
            }
        }

        return null
    }

    fun isSupportedUrl(url: String): Boolean = matchUrl(url) != null

    /**
     * Returns true if [url] matches a supported extractor/service URL, or if [url] is a
     * root/homepage URL of a platform whose subpaths are matched by a non-generic extractor.
     */
    fun isSupportedPlatformOrUrl(url: String): Boolean {
        if (isSupportedUrl(url)) return true
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
        val path = uri.path
        if (path.isNullOrEmpty() || path == "/") {
            val base = trimmed.trimEnd('/')
            return isSupportedUrl("$base/feed/recommended") ||
                isSupportedUrl("$base/watch") ||
                isSupportedUrl("$base/videos")
        }
        return false
    }

    fun isSupportedSingleItem(url: String): Boolean {
        val match = matchUrl(url) ?: return false
        return !match.isListing &&
            PageContextClassifier.classify(url) != PageContextClassifier.PageType.LISTING
    }

    private fun getExtractors(): List<CompiledExtractor> {
        cachedExtractors?.let { return it }
        synchronized(this) {
            cachedExtractors?.let { return it }
            val loaded = loadExtractorsFromJson()
            cachedExtractors = loaded
            return loaded
        }
    }

    private fun loadExtractorsFromJson(): List<CompiledExtractor> {
        val stream = openExtractorsStream() ?: return emptyList()
        val compiled = mutableListOf<CompiledExtractor>()
        var failures = 0
        stream.use { input ->
            val root = JsonParser.parseReader(InputStreamReader(input, Charsets.UTF_8)).asJsonObject
            val array = root.getAsJsonArray("extractors") ?: return emptyList()
            for (elem in array) {
                val obj = elem.asJsonObject
                val name = obj.get("ie")?.asString ?: continue
                val rawPattern = obj.get("pattern")?.asString ?: continue
                val pattern = compilePythonRegex(rawPattern)
                if (pattern != null) {
                    compiled.add(CompiledExtractor(name, pattern))
                } else {
                    failures++
                }
            }
        }
        failedPatternCount = failures
        return compiled
    }

    private fun openExtractorsStream(): java.io.InputStream? {
        appContext?.let { ctx ->
            runCatching { return ctx.assets.open("ytdlp_extractors.json") }
        }
        // Fallback for JVM unit tests
        val candidates = listOf(
            File("app/src/main/assets/ytdlp_extractors.json"),
            File("src/main/assets/ytdlp_extractors.json")
        )
        for (file in candidates) {
            if (file.exists()) {
                return file.inputStream()
            }
        }
        return ExtractorSupportRegistry::class.java.classLoader
            ?.getResourceAsStream("ytdlp_extractors.json")
    }

    /**
     * Converts a Python `_VALID_URL` regex string into a Java [Pattern].
     * Handles Python-specific constructs that Java `Pattern` rejects:
     * - Named groups `(?P<name>...)` -> `(?:...)`
     * - Named backreferences `(?P=name)` -> `.*`
     * - `#` and unescaped `[` inside `[...]` character classes (in `(?x)` verbose mode, Java
     *   treats `#` inside `[...]` as a comment and `[` as character-class intersection)
     * - Conditional groups `(?(cond)yes|no)` -> `(?:yes|no)` or `(?:yes)?`
     */
    internal fun compilePythonRegex(raw: String): Pattern? {
        val sanitized = sanitizePythonRegex(raw)
        return runCatching {
            Pattern.compile(sanitized, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CHARACTER_CLASS)
        }.getOrNull()
    }

    internal fun sanitizePythonRegex(raw: String): String {
        val step1 = raw
            .replace(PYTHON_NAMED_GROUP_REGEX, "(?:")
            .replace(PYTHON_BACKREF_REGEX, ".*")
        val step2 = rewritePythonConditionals(step1)
        return escapeCharClassesForJava(step2)
    }

    private fun escapeCharClassesForJava(pattern: String): String {
        val sb = StringBuilder(pattern.length + 16)
        var i = 0
        var inCharClass = false
        var charClassStart = -1
        while (i < pattern.length) {
            val c = pattern[i]
            if (c == '\\' && i + 1 < pattern.length) {
                sb.append(c).append(pattern[i + 1])
                i += 2
                continue
            }
            if (!inCharClass) {
                if (c == '[') {
                    inCharClass = true
                    charClassStart = i
                }
                sb.append(c)
            } else {
                val isFirstChar = (i == charClassStart + 1) ||
                    (i == charClassStart + 2 && pattern[charClassStart + 1] == '^')
                when {
                    c == ']' && !isFirstChar -> {
                        inCharClass = false
                        sb.append(c)
                    }
                    c == '#' -> sb.append("\\#")
                    c == '[' -> sb.append("\\[")
                    else -> sb.append(c)
                }
            }
            i++
        }
        return sb.toString()
    }

    private fun rewritePythonConditionals(pattern: String): String {
        var current = pattern
        // Iterate until no `(?(...)` conditionals remain (handles nested conditionals too).
        while (true) {
            val idx = findConditionalStart(current)
            if (idx < 0) break
            val condEnd = current.indexOf(')', idx + 3)
            if (condEnd < 0) break

            // Scan to matching ')' of the outer `(?(cond)...)`, tracking top-level `|`
            var depth = 1
            var inClass = false
            var classStart = -1
            var topLevelPipe = -1
            var pos = condEnd + 1
            while (pos < current.length && depth > 0) {
                val c = current[pos]
                if (c == '\\' && pos + 1 < current.length) {
                    pos += 2
                    continue
                }
                if (!inClass) {
                    when (c) {
                        '[' -> {
                            inClass = true
                            classStart = pos
                        }
                        '(' -> depth++
                        ')' -> depth--
                        '|' -> if (depth == 1 && topLevelPipe < 0) topLevelPipe = pos
                    }
                } else {
                    val isFirst = (pos == classStart + 1) ||
                        (pos == classStart + 2 && current[classStart + 1] == '^')
                    if (c == ']' && !isFirst) {
                        inClass = false
                    }
                }
                pos++
            }
            if (depth != 0) break
            val closeParen = pos - 1
            val replacement = if (topLevelPipe >= 0) {
                val yesBranch = current.substring(condEnd + 1, topLevelPipe)
                val noBranch = current.substring(topLevelPipe + 1, closeParen)
                "(?:$yesBranch|$noBranch)"
            } else {
                val yesBranch = current.substring(condEnd + 1, closeParen)
                "(?:$yesBranch)?"
            }
            current = current.substring(0, idx) + replacement + current.substring(closeParen + 1)
        }
        return current
    }

    private fun findConditionalStart(pattern: String): Int {
        var i = 0
        var inClass = false
        var classStart = -1
        while (i < pattern.length - 2) {
            val c = pattern[i]
            if (c == '\\' && i + 1 < pattern.length) {
                i += 2
                continue
            }
            if (!inClass) {
                if (c == '[') {
                    inClass = true
                    classStart = i
                } else if (c == '(' && pattern[i + 1] == '?' && pattern[i + 2] == '(') {
                    return i
                }
            } else {
                val isFirst = (i == classStart + 1) ||
                    (i == classStart + 2 && pattern[classStart + 1] == '^')
                if (c == ']' && !isFirst) {
                    inClass = false
                }
            }
            i++
        }
        return -1
    }

    private val PYTHON_NAMED_GROUP_REGEX = Regex("""\(\?P<[^>]+>""")
    private val PYTHON_BACKREF_REGEX = Regex("""\(\?P=[^)]+\)""")
}
