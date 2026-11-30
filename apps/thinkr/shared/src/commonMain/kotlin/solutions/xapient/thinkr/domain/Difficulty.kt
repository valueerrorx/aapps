package solutions.xapient.thinkr.domain

// Globale Schwierigkeit: pace streckt alle Fristen, Anzeige- und Fallzeiten (>1 = mehr Zeit); key ist das Speicherflag
enum class Difficulty(val key: String, val pace: Double) {
    EASY("1", 1.5),
    NORMAL("0", 1.0),
    HARD("2", 0.8);

    companion object {
        fun of(key: String?): Difficulty? = entries.firstOrNull { it.key == key }
    }
}
