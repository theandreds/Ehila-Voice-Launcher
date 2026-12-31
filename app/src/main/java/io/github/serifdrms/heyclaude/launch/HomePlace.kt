package io.github.serifdrms.heyclaude.launch

import java.net.URI
import java.net.URLDecoder

/**
 * Makes sense of what the user enters as home: an address, coordinates, or a Google Maps link.
 * Pure text work, because the app has no internet access and can't follow a link itself.
 */
object HomePlace {

    private const val NUMBER = """-?\d{1,3}(?:\.\d+)?"""
    private val Coordinates = Regex("""^(?:loc:)?\s*($NUMBER)\s*,\s*($NUMBER)$""")
    private val Pin = Regex("""!3d($NUMBER)!4d($NUMBER)""")
    private val Address = Regex("""(?:https?://|(?:www\.|maps\.)?google\.|maps\.app\.goo\.gl/|goo\.gl/)\S+""", RegexOption.IGNORE_CASE)
    private val GoogleHost = Regex("""(?:www\.|maps\.)?google\.(?:[a-z]{2,3}|co\.[a-z]{2}|com\.[a-z]{2})""")

    /** What to keep: coordinates or an address if they can be read, else the link. Null for a link to somewhere else. */
    fun read(input: String): String? {
        val text = input.trim().replace(Regex("""\s+"""), " ")
        if (text.isEmpty()) return null
        coordinates(text)?.let { return it }
        val link = Address.find(text)?.value ?: return text
        val full = if (link.startsWith("http", ignoreCase = true)) link else "https://$link"
        val uri = runCatching { URI(full.replace("|", "%7C")) }.getOrNull() ?: return null
        if (!isMaps(uri)) return null
        fromLink(uri)?.let { return it }
        // Shared text can carry the address next to the link. A name alone could be found anywhere.
        val rest = text.replace(link, "").trim(' ', ',', '-')
        if (rest.any(Char::isDigit) && rest.any(Char::isLetter)) return rest
        return "https://" + full.substringAfter("://")
    }

    /** Only Maps knows where the link leads, so it can't be navigated to; see HomeCommand.showLink. */
    fun isLink(place: String): Boolean = place.startsWith("https://")

    fun isPoint(place: String): Boolean = Coordinates.matches(place)

    private fun isMaps(uri: URI): Boolean {
        val host = uri.host?.lowercase() ?: return false
        val path = uri.path.orEmpty()
        return when {
            uri.userInfo != null -> false
            host == "maps.app.goo.gl" -> path.length > 1
            host == "goo.gl" -> path.startsWith("/maps/")
            GoogleHost.matches(host) -> host.startsWith("maps.") || path == "/maps" || path.startsWith("/maps/")
            else -> false
        }
    }

    private fun fromLink(uri: URI): String? {
        val path = uri.rawPath.orEmpty()
        if ("/place/" in path) {
            // The pin itself. The numbers after the @ are only where the map was centred.
            Pin.findAll(path).lastOrNull()?.let { return coordinates("${it.groupValues[1]},${it.groupValues[2]}") }
            val name = decode(path.substringAfter("/place/").substringBefore("/"))
            return coordinates(name) ?: name.takeIf { it.any(Char::isDigit) && it.any(Char::isLetter) }
        }
        val values = uri.rawQuery.orEmpty().split("&").associate { it.substringBefore("=") to decode(it.substringAfter("=", "")) }
        return listOf("destination", "daddr", "query", "q").firstNotNullOfOrNull { values[it]?.takeIf(String::isNotBlank) }
            ?.let { coordinates(it) ?: it }
    }

    private fun decode(text: String): String = runCatching { URLDecoder.decode(text, "UTF-8") }.getOrDefault(text).trim()

    private fun coordinates(text: String): String? {
        val (latitude, longitude) = Coordinates.find(text)?.destructured ?: return null
        // Whole numbers are more likely part of an address than a place on the map.
        if ('.' !in latitude || '.' !in longitude) return null
        if (latitude.toDouble() !in -90.0..90.0 || longitude.toDouble() !in -180.0..180.0) return null
        return "$latitude,$longitude"
    }
}
