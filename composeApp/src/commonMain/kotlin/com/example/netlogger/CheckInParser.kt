package com.example.netlogger

/** What was heard in one check-in transmission. */
data class HeardCheckIn(
    /** Call signs heard, in order, without net control's own call or the repeater. */
    val callsigns: List<String>,
    val name: String,
    val location: String,
    val power: Power,
    /** Anything else said, such as "no traffic" or "with traffic". */
    val notes: String,
    /** The raw words the recognizer produced. */
    val transcript: String,
)

/**
 * Pulls a call sign, name, location and power source out of a spoken check-in such as
 * "kilo one alpha bravo charlie Matt North Adams on battery".
 *
 * This is a best guess from word order and a few marker words ("name is", "in", "from"); every
 * field can be corrected by hand, and the original words are kept alongside.
 */
object CheckInParser {

    private val FILLER = setOf(
        "this", "is", "my", "and", "i", "am", "im", "here", "checking", "check", "checkin", "with",
        "net", "control", "station", "calling", "go", "ahead", "please", "roger", "copy", "thanks",
        "thank", "you", "good", "morning", "hello", "hi", "the", "a", "an", "for", "to", "its",
        "again", "stand", "standing", "by", "standby", "also", "out", "of",
    )

    /** Words that start talk about traffic or announcements rather than a name or place. */
    private val NOTE_WORDS = setOf(
        "traffic", "announcement", "announcements", "emergency", "priority", "no", "message",
        "messages", "have", "has", "with", "and",
    )

    private val LOCATION_MARKERS = setOf("in", "from", "qth", "located", "at")

    /**
     * The first alternative transcript that contains a call sign other than those in [ignore]
     * (net control's own call, the repeater), or null if none does.
     */
    fun parse(alternatives: List<String>, ignore: Set<String> = emptySet()): HeardCheckIn? {
        val skip = ignore.map { it.uppercase() }.toSet()
        for (alt in alternatives) {
            parseOne(alt, skip, weak = false)?.let { return it }
        }
        // Nothing sounded like a call sign: try again counting letter names ("kay", "vee", "double you").
        for (alt in alternatives) {
            parseOne(alt, skip, weak = true)?.let { return it }
        }
        return null
    }

    private fun parseOne(transcript: String, skip: Set<String>, weak: Boolean): HeardCheckIn? {
        val tokens = CallsignParser.tokenize(transcript)
        val hits = CallsignParser.locate(tokens, weak)
        val callsigns = hits.map { it.callsign }.filter { it !in skip }.distinct()
        if (callsigns.isEmpty()) return null

        // Words that were part of any call sign (even ignored ones) are not details.
        val consumed = hits.flatMap { it.tokens.toList() }.toSet()
        val words = tokens.filterIndexed { i, _ -> i !in consumed }.toMutableList()

        // Power source, plus the little words around it ("on battery power").
        var power = Power.UNSPECIFIED
        val pi = words.indexOfFirst { it in POWER_WORDS }
        if (pi >= 0) {
            power = if (words[pi] == "commercial" || words[pi] == "mains") Power.COMMERCIAL else Power.BATTERY
            words.removeAt(pi)
            if (pi < words.size && words[pi] == "power") words.removeAt(pi)
            if (pi - 1 >= 0 && words[pi - 1] in setOf("on", "by", "using", "running")) words.removeAt(pi - 1)
        }

        val used = BooleanArray(words.size)
        var name = ""
        var location = ""

        // "name is Matt"
        val ni = words.indexOf("name")
        if (ni >= 0) {
            used[ni] = true
            var k = ni + 1
            if (words.getOrNull(k) == "is") {
                used[k] = true
                k++
            }
            if (k < words.size && words[k] !in FILLER) {
                name = words[k]
                used[k] = true
            }
        }

        // "in North Adams", "from Pittsfield", "QTH is Lanesborough"
        val li = words.indices.firstOrNull { !used[it] && words[it] in LOCATION_MARKERS }
        if (li != null) {
            used[li] = true
            var k = li + 1
            if (words.getOrNull(k) == "is") {
                used[k] = true
                k++
            }
            val place = mutableListOf<String>()
            while (k < words.size && !used[k] && words[k] !in NOTE_WORDS) {
                if (words[k] !in FILLER) place.add(words[k])
                used[k] = true
                k++
            }
            location = place.joinToString(" ")
        }

        // Whatever is left: name first, then location, then anything about traffic.
        val rest = words.indices.filter { !used[it] && words[it] !in FILLER }.map { words[it] }
        val lead = rest.takeWhile { it !in NOTE_WORDS }.toMutableList()
        val tail = rest.drop(lead.size)
        if (name.isEmpty() && lead.isNotEmpty()) name = lead.removeAt(0)
        if (location.isEmpty() && lead.isNotEmpty()) {
            location = lead.joinToString(" ")
            lead.clear()
        }
        val notes = (lead + tail).joinToString(" ")

        return HeardCheckIn(
            callsigns = callsigns,
            name = CallsignParser.titleCase(name),
            location = CallsignParser.titleCase(location),
            power = power,
            notes = notes,
            transcript = transcript.trim(),
        )
    }

    private val POWER_WORDS = setOf("battery", "batteries", "commercial", "mains")
}
