package org.stypox.dicio.skills.turbosuite

/**
 * Turns a small subset of Dicio's sentence syntax into a regex at runtime, so that commands
 * provided by other apps (as data) can be matched without compiling them into the app:
 * words, `.name.` free-text captures, `(a|b)` groups, and `?` after a word or group for "optional".
 */
class SentencePattern private constructor(
    private val regex: Regex,
    private val literalWords: Int,
    private val captureNames: List<String>,
) {
    class Match(val captures: Map<String, String>, val score: Float)

    fun match(input: String): Match? {
        val m = regex.matchEntire(input) ?: return null
        // numbered groups only (named groups need Android 8); the only capturing groups are the free-text ones
        val captures = captureNames.withIndex().associate { (i, name) ->
            name to (m.groupValues.getOrNull(i + 1) ?: "").trim()
        }
        val capturedWords = captures.values.sumOf { it.split(" ").count { w -> w.isNotEmpty() } }
        val total = (literalWords + capturedWords).coerceAtLeast(1)
        // the more of the sentence is fixed words (not free text), the surer the match
        return Match(captures, 0.7f + 0.3f * literalWords / total)
    }

    private class Parser(val s: String) {
        var i = 0
        var literals = 0
        val names = mutableListOf<String>()

        fun parseAlternatives(): String {
            val alts = mutableListOf(parseSequence())
            while (i < s.length && s[i] == '|') {
                i++
                alts.add(parseSequence())
            }
            return alts.joinToString("|")
        }

        fun parseSequence(): String {
            val parts = mutableListOf<Pair<String, Boolean>>() // regex, optional
            while (i < s.length && s[i] != ')' && s[i] != '|') {
                if (s[i].isWhitespace()) { i++; continue }
                val piece = parseElement()
                var optional = false
                if (i < s.length && s[i] == '?') { optional = true; i++ }
                parts.add(piece to optional)
            }
            val sb = StringBuilder()
            parts.forEachIndexed { idx, (re, opt) ->
                if (idx == 0) {
                    sb.append(if (opt) "(?:$re\\s+)?" else re)
                } else {
                    sb.append(if (opt) "(?:\\s+$re)?" else "\\s+$re")
                }
            }
            return sb.toString()
        }

        fun parseElement(): String {
            val c = s[i]
            if (c == '(') {
                i++
                val inner = parseAlternatives()
                if (i < s.length && s[i] == ')') i++
                return "(?:$inner)"
            }
            if (c == '.') {
                val end = s.indexOf('.', i + 1)
                if (end > i) {
                    val name = s.substring(i + 1, end).lowercase().filter { it.isLetterOrDigit() }
                    i = end + 1
                    names.add(name)
                    return "(.+?)"
                }
            }
            val start = i
            while (i < s.length && !s[i].isWhitespace() && s[i] !in "()|?") i++
            val word = s.substring(start, i).lowercase()
            if (word.isEmpty()) { i++; return "" }
            literals++
            return Regex.escape(word)
        }
    }

    companion object {
        fun compile(sentence: String): SentencePattern? = try {
            val p = Parser(sentence.trim())
            val body = p.parseAlternatives()
            SentencePattern(Regex("^(?:$body)$", RegexOption.IGNORE_CASE), p.literals, p.names)
        } catch (_: Exception) {
            null
        }

        /** Lowercases and strips punctuation (except apostrophes) like the speech recognizer output. */
        fun normalize(input: String): String =
            input.lowercase().replace(Regex("[^\\p{L}\\p{N}' ]"), " ").replace(Regex("\\s+"), " ").trim()
    }
}
