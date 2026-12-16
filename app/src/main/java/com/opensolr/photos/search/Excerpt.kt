package com.opensolr.photos.search

/** The piece of a page's text where the words searched for stand, and where in it they are. */
class Excerpt(val text: String, val marks: List<IntRange>) {

    companion object {
        private const val WIDTH = 150
        private val WORD = Regex("[\\p{L}\\p{N}]+")

        /** The words of a search, without its operators; what is left out of it ([-word]) is no word to look for. */
        fun wordsOf(query: String): List<String> = query.split(Regex("\\s+")).filterNot { it.startsWith("-") }
            .flatMap { part -> WORD.findAll(part).map { it.value } }.map { plain(it) }.filter { it.length >= 2 }.distinct()

        // one letter for one letter, so a place in the plain text is the same place in the text
        private fun plain(text: String): String {
            val out = StringBuilder(text.length)
            text.forEach { c ->
                val d = if (c.code < 128) c else java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD).firstOrNull() ?: c
                out.append(d.lowercaseChar())
            }
            return out.toString()
        }

        private val SPACES = Regex("\\s+")

        /** Whether [meaning] is nothing but a piece of [text]. */
        fun isFrom(meaning: String, text: String): Boolean {
            val m = meaning.replace(SPACES, " ").trim().trimEnd('…', '.', ' ')
            return m.isNotEmpty() && text.replace(SPACES, " ").contains(m)
        }

        /** Null when none of [words] is in [text]: the page was found by its meaning. */
        fun of(text: String, words: List<String>): Excerpt? {
            if (words.isEmpty() || text.isBlank()) return null
            val low = plain(text)
            // a word found is one that begins as the one searched for
            val found = WORD.findAll(low).mapNotNull { m -> words.firstOrNull { m.value.startsWith(it) }?.let { m.range to it } }.toList()
            if (found.isEmpty()) return null
            // the place where most of the words are together
            var best = 0
            var most = 0
            var end = 0
            val inside = HashMap<String, Int>()
            for (start in found.indices) {
                if (end < start) end = start
                while (end < found.size && found[end].first.last - found[start].first.first < WIDTH) { inside.merge(found[end].second, 1, Int::plus); end++ }
                if (inside.size > most) { most = inside.size; best = start }
                inside.computeIfPresent(found[start].second) { _, n -> if (n > 1) n - 1 else null }
            }
            val from = found[best].first.first.let { at -> if (at < WIDTH / 4) 0 else low.indexOf(' ', at - WIDTH / 4).let { if (it in 0 until at) it + 1 else at } }
            val to = (from + WIDTH).let { at -> if (at >= text.length) text.length else text.lastIndexOf(' ', at).let { if (it > from) it else at } }
            val head = if (from > 0) "…" else ""
            val piece = head + text.substring(from, to).replace('\n', ' ') + if (to < text.length) "…" else ""
            return Excerpt(piece, found.filter { it.first.first >= from && it.first.last < to }.map { (r, _) -> (r.first - from + head.length)..(r.last - from + head.length) })
        }
    }
}
