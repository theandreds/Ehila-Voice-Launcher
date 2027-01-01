package io.github.serifdrms.heyclaude.ui

import java.text.Normalizer

/** One thing that can be found: its [title] as shown, and other [words] people may look for. */
class SearchEntry<T>(val target: T, val title: String, words: String) {
    internal val titleWords = simplify(title).split(' ').filter { it.isNotEmpty() }
    internal val otherWords = simplify(words).split(' ').filter { it.isNotEmpty() }
    internal val plainTitle = titleWords.joinToString(" ")
}

/**
 * Finds options by title or related words, best match first. Every word typed has to match
 * something; accents and capitals don't matter, and longer words may contain one typing mistake.
 * Words of one or two letters, such as "mi" or "to", only count when nothing longer was typed.
 */
fun <T> search(query: String, entries: List<SearchEntry<T>>): List<SearchEntry<T>> {
    val all = simplify(query).split(' ').filter { it.isNotEmpty() }
    val typed = all.filter { it.length > 2 }.ifEmpty { all }
    if (typed.isEmpty()) return emptyList()
    val whole = all.joinToString(" ")
    return entries.mapNotNull { entry ->
        var total = if (entry.plainTitle.startsWith(whole)) -10 else 0
        for (word in typed) total += rank(word, entry) ?: return@mapNotNull null
        entry to total
    }.sortedBy { it.second }.map { it.first }
}

/** What to add to [query] to complete it to [title], or null if the title doesn't start that way. */
fun completion(query: String, title: String): String? {
    if (query.isBlank() || query.length >= title.length) return null
    return if (simplify(title.take(query.length)) == simplify(query)) title.drop(query.length) else null
}

private fun rank(word: String, entry: SearchEntry<*>): Int? = when {
    entry.titleWords.any { it.startsWith(word) } -> 0
    entry.otherWords.any { it.startsWith(word) } -> 2
    word.length >= 3 && entry.titleWords.any { word in it } -> 3
    word.length >= 3 && entry.otherWords.any { word in it } -> 4
    word.length >= 4 && entry.titleWords.any { nearlyStarts(it, word) } -> 5
    word.length >= 4 && entry.otherWords.any { nearlyStarts(it, word) } -> 6
    else -> null
}

/** Whether [full] starts with something at most one typing mistake away from [word]. */
private fun nearlyStarts(full: String, word: String): Boolean =
    (word.length - 1..word.length + 1).any { it <= full.length && distance(full.take(it), word) <= 1 }

/** Edit distance in which swapping two neighbouring letters counts as one mistake. */
private fun distance(a: String, b: String): Int {
    val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
    for (i in 1..a.length) for (j in 1..b.length) {
        val change = if (a[i - 1] == b[j - 1]) 0 else 1
        d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + change)
        if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
            d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
    }
    return d[a.length][b.length]
}

private fun simplify(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
    .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
    .map { if (it.isLetterOrDigit()) it else ' ' }
    .joinToString("")
