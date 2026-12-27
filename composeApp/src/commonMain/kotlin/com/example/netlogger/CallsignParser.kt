package com.example.netlogger

/** A call sign found in speech, and which word positions it was spoken in. */
data class CallsignHit(val callsign: String, val tokens: IntRange)

/**
 * Turns what the speech recognizer heard into call signs.
 *
 * Handles phonetics ("kilo one foxtrot foxtrot kilo"), spelled letters ("k 1 f f k"),
 * callsigns the recognizer already wrote out ("K1FFK"), and, as a second try, letters the recognizer
 * wrote as the word for the letter's name ("kay one vee en", "double you one see tee").
 */
object CallsignParser {

    private val nato = mapOf(
        "alpha" to 'A', "alfa" to 'A', "bravo" to 'B', "charlie" to 'C', "delta" to 'D',
        "echo" to 'E', "foxtrot" to 'F', "golf" to 'G', "hotel" to 'H', "india" to 'I',
        "juliet" to 'J', "juliett" to 'J', "kilo" to 'K', "lima" to 'L', "mike" to 'M',
        "november" to 'N', "oscar" to 'O', "papa" to 'P', "quebec" to 'Q', "romeo" to 'R',
        "sierra" to 'S', "tango" to 'T', "uniform" to 'U', "victor" to 'V', "whiskey" to 'W',
        "whisky" to 'W', "xray" to 'X', "yankee" to 'Y', "zulu" to 'Z',
    )

    private val digitWords = mapOf(
        "zero" to '0', "one" to '1', "two" to '2', "three" to '3', "four" to '4',
        "five" to '5', "fife" to '5', "six" to '6', "seven" to '7', "eight" to '8',
        "nine" to '9', "niner" to '9',
    )

    /**
     * Words that are really the name of a letter or digit. These are also everyday words ("see", "you", "are",
     * "to"), so they are only used when no call sign turns up without them.
     */
    private val weakLetters = mapOf(
        "bee" to 'B', "be" to 'B', "see" to 'C', "sea" to 'C', "cee" to 'C', "dee" to 'D', "ef" to 'F', "eff" to 'F',
        "gee" to 'G', "aitch" to 'H', "eye" to 'I', "jay" to 'J', "kay" to 'K', "el" to 'L', "ell" to 'L',
        "em" to 'M', "en" to 'N', "oh" to 'O', "pee" to 'P', "queue" to 'Q', "cue" to 'Q', "are" to 'R',
        "ess" to 'S', "tee" to 'T', "tea" to 'T', "you" to 'U', "vee" to 'V', "ex" to 'X', "why" to 'Y',
        "zee" to 'Z', "zed" to 'Z',
    )

    private val weakDigits = mapOf(
        "won" to '1', "to" to '2', "too" to '2', "for" to '4', "fore" to '4', "ate" to '8',
    )

    // US-style callsign: 1-2 letter prefix (A/K/N/W first), one digit, 1-3 letter suffix.
    private val callsignPattern = Regex("[AKNW][A-Z]?[0-9][A-Z]{1,3}")
    private val wholeCallsign = Regex("^[AKNW][A-Z]?[0-9][A-Z]{1,3}$")

    /** Maps one spoken token to the characters it stands for, or null if it isn't callsign material. */
    private fun tokenChars(token: String, weak: Boolean): String? {
        nato[token]?.let { return it.toString() }
        digitWords[token]?.let { return it.toString() }
        if (weak) {
            weakLetters[token]?.let { return it.toString() }
            weakDigits[token]?.let { return it.toString() }
        }
        if (token.length == 1 && token[0].isLetterOrDigit()) return token.uppercase()
        // Recognizer wrote a whole callsign (e.g. "k1ffk").
        if (wholeCallsign.matches(token.uppercase())) return token.uppercase()
        return null
    }

    /** Lower-case words with punctuation removed. */
    fun tokenize(transcript: String): List<String> {
        val cleaned = transcript.lowercase()
            // "x-ray" and "x ray" (the recognizer often hears two words) are one letter, X.
            .replace(Regex("\\b(?:e?x)[ -]ray\\b"), "xray")
            .replace(Regex("\\bdouble[ -]?(?:u|you)\\b"), "w")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        return if (cleaned.isEmpty()) emptyList() else cleaned.split(" ")
    }

    /** Every call sign in the words, with the word positions it was spoken in. */
    fun locate(tokens: List<String>, weak: Boolean = false): List<CallsignHit> {
        val hits = mutableListOf<CallsignHit>()
        var i = 0
        while (i < tokens.size) {
            val run = StringBuilder()
            val owner = mutableListOf<Int>() // owner[charIndex] = which word the character came from
            var j = i
            while (j < tokens.size) {
                val chars = tokenChars(tokens[j], weak) ?: break
                run.append(chars)
                repeat(chars.length) { owner.add(j) }
                j++
            }
            if (j == i) {
                i++
                continue
            }
            for (m in callsignPattern.findAll(run.toString())) {
                hits.add(CallsignHit(m.value, owner[m.range.first]..owner[m.range.last]))
            }
            i = j
        }
        return hits
    }

    /** Every callsign found in one transcript, in order heard. */
    fun callsigns(transcript: String, weak: Boolean = false): List<String> =
        locate(tokenize(transcript), weak).map { it.callsign }.distinct()

    /** First callsign found across the recognizer's alternative transcripts. */
    fun firstCallsign(alternatives: List<String>): String? =
        alternatives.firstNotNullOfOrNull { callsigns(it).firstOrNull() }
            ?: alternatives.firstNotNullOfOrNull { callsigns(it, weak = true).firstOrNull() }

    fun power(transcript: String): Power {
        val t = transcript.lowercase()
        return when {
            "battery" in t || "batteries" in t -> Power.BATTERY
            "commercial" in t || "mains" in t -> Power.COMMERCIAL
            else -> Power.UNSPECIFIED
        }
    }

    /** "pittsfield massachusetts" -> "Pittsfield Massachusetts". */
    fun titleCase(text: String): String =
        text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ") { w ->
            w.replaceFirstChar { it.uppercase() }
        }
}
