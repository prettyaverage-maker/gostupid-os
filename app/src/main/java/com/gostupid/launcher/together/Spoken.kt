package com.gostupid.launcher.together

/**
 * Times and lengths of time the way people say them: "quarter to seven", "half past nine tonight",
 * "an hour and a quarter". The model is told to copy these as said and not work them out; the
 * arithmetic is done here, where it is always right.
 */

private val UNITS = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
    "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
private val TENS = mapOf("twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90)

/** Number words as digits: "twenty five to six" is "25 to 6". Everything else is left as it was. */
fun numberWords(s: String): String {
    val out = mutableListOf<String>()
    val words = s.lowercase().replace('-', ' ').split(' ').filter { it.isNotBlank() }
    var i = 0
    while (i < words.size) {
        val w = words[i]
        val ten = TENS[w]
        val unit = UNITS.indexOf(w)
        when {
            ten != null -> {
                val next = words.getOrNull(i + 1)?.let { UNITS.indexOf(it) }?.takeIf { it in 1..9 }
                if (next != null) { out += (ten + next).toString(); i++ } else out += ten.toString()
            }
            unit >= 0 -> out += unit.toString()
            else -> out += w
        }
        i++
    }
    return out.joinToString(" ")
}

private val EVENING = Regex("\\b(tonight|this evening|in the evening|evening|at night|night|in the afternoon|afternoon|pm|p\\.m\\.?)\\b")
private val MORNING = Regex("\\b(in the morning|this morning|morning|am|a\\.m\\.?)\\b")
private val CLOCK_NOISE = Regex("\\b(tomorrow|today|o'?clock|sharp|at|around|about|by|for|the|on|please)\\b")
private val RELATIVE = Regex("^(quarter|half|\\d{1,2})(?: minutes?| mins?)? (to|before|til|till|until|past|after) (\\d{1,2})$")
private val TWO = Regex("^(\\d{1,2})[ :.](\\d{2})$")
private val GLUED = Regex("(\\d)(am|pm)\\b")

/** A clock time as said. Without morning or evening in it, whichever comes round next. */
fun spokenClock(said: String, now: Long): Pair<Int, Int>? {
    var t = said.trim().lowercase().replace(GLUED, "$1 $2")
    val evening = EVENING.containsMatchIn(t)
    val morning = !evening && MORNING.containsMatchIn(t)
    if (Regex("\\b(noon|midday)\\b").containsMatchIn(t)) return 12 to 0
    if (t.contains("midnight")) return 0 to 0
    t = t.replace(EVENING, " ").replace(MORNING, " ").replace(CLOCK_NOISE, " ").replace("a quarter", "quarter").replace("half an hour", "half")
    t = numberWords(t).replace(Regex("\\s+"), " ").trim()

    val (hour, minute) = RELATIVE.find(t)?.let { m ->
        val off = when (m.groupValues[1]) { "quarter" -> 15; "half" -> 30; else -> m.groupValues[1].toInt() }
        val h = m.groupValues[3].toInt()
        if (off !in 1..59 || h !in 0..23) return null
        if (m.groupValues[2] in listOf("past", "after")) h to off else (h + 23) % 24 to 60 - off
    } ?: TWO.find(t)?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }
    ?: t.toIntOrNull()?.let { it to 0 }
    ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return when {
        evening -> (if (hour < 12) hour + 12 else hour) to minute
        morning -> hour % 12 to minute
        hour == 0 || hour > 12 -> hour to minute
        else -> listOf(hour % 12, hour % 12 + 12).minByOrNull { minutesUntil(it, minute, now) }!! to minute
    }
}

/** A length of time as said, in seconds: "an hour and a quarter", "six and a half minutes", "twenty minutes". */
fun spokenDuration(said: String): Long? {
    var t = numberWords(said.trim().lowercase().replace(Regex("\\b(for|about|around|just|another|in|the|of)\\b"), " ")).replace(Regex("\\s+"), " ").trim()
    t = t.replace("a couple", "2").replace("a few", "3")
        .replace(Regex("^half (?:an? )?(hour|minute)"), "0.5 $1")
        .replace(Regex("^(?:a )?quarter (?:an? )?hour"), "15 minutes")
        .replace(Regex("\\b(?:an?|1) (hour|minute|second)s? and a half\\b"), "1.5 $1")
        .replace(Regex("\\b(?:an?|1) (hour|minute|second)s? and a quarter\\b"), "1.25 $1")
        .replace(Regex("^(hour|minute)s? and a half\\b"), "1.5 $1")
        .replace(Regex("^(hour|minute)s? and a quarter\\b"), "1.25 $1")
        .replace(Regex("\\b(\\d+) and a half\\b"), "$1.5")
        .replace(Regex("\\b(\\d+) and a quarter\\b"), "$1.25")
        .replace(Regex("\\b(\\d+) (hour|minute|second)s? and a half\\b"), "$1.5 $2")
        .replace(Regex("\\ban? (hour|minute|second)\\b"), "1 $1")
        .replace(Regex("^(hour|minute|second)\\b"), "1 $1")
    return duration(t)
}
