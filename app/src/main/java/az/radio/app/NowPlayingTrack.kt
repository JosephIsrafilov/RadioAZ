package az.radio.app

/** Only information supplied by the broadcaster; a missing artist is never guessed. */
data class NowPlayingTrack(val title: String, val artist: String? = null) {
    val displayText: String get() = artist?.let { "$it — $title" } ?: title

    companion object {
        private fun clean(value: String?): String? = value
            ?.replace('\u0000', ' ')
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        fun fromBroadcast(title: String?, artist: String?, stationName: String?): NowPlayingTrack? {
            val name = clean(title) ?: return null
            if (name.equals(clean(stationName), ignoreCase = true)) return null
            val performer = clean(artist)
            if (performer != null) return NowPlayingTrack(name, performer)
            // ICY commonly sends a single StreamTitle="Artist - Song" field.
            val parts = name.split(Regex("\\s+[-–—]\\s+"), limit = 2)
            return if (parts.size == 2 && parts.all { it.isNotBlank() }) {
                NowPlayingTrack(parts[1].trim(), parts[0].trim())
            } else NowPlayingTrack(name)
        }
    }
}
