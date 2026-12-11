package lu.govjobs.monitor.data.parser

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Turns the many spellings GovJobs uses for the same page into one canonical URL.
 *
 * GovJobs serves detail links protocol relative ("//govjobs.public.lu/fr/...") and its pagination
 * links carry an internal "/content/govjobs" prefix that resolves to the same document as the
 * public "/fr/..." path. Both forms must collapse to one identity.
 */
object UrlNormalizer {

    private val TRACKING_PARAMS = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
        "gclid", "fbclid", "msclkid", "yclid", "igshid", "mc_cid", "mc_eid",
        "mtm_source", "mtm_medium", "mtm_campaign", "mtm_keyword", "mtm_content",
        "_ga", "_gl", "chash", "cache", "cb", "ts"
    )

    private const val INTERNAL_PREFIX = "/content/govjobs"
    private val DATE_IN_PATH = Regex("(?<![0-9])(20[0-9]{2})([0-1][0-9])([0-3][0-9])(?![0-9])")
    private val MULTI_SLASH = Regex("/{2,}")

    /**
     * Resolves [href] against [baseUrl] and strips everything that is meaningless for identity:
     * fragment, tracking parameters, the internal content prefix, host case and "www.".
     * Remaining query parameters are sorted so that parameter order cannot change the identity.
     */
    fun canonicalize(href: String?, baseUrl: String? = null): String? {
        val raw = TextNorm.clean(href) ?: return null
        val resolved = resolve(raw, baseUrl) ?: return null
        return try {
            val uri = URI(resolved)
            val scheme = "https"
            var host = (uri.host ?: return null).lowercase()
            if (host.startsWith("www.")) host = host.removePrefix("www.")
            var path = uri.rawPath ?: "/"
            path = MULTI_SLASH.replace(path, "/")
            if (path.startsWith(INTERNAL_PREFIX)) {
                path = path.removePrefix(INTERNAL_PREFIX)
                if (path.isEmpty()) path = "/"
            }
            if (path.length > 1 && path.endsWith("/")) path = path.dropLast(1)
            val query = canonicalQuery(uri.rawQuery)
            buildString {
                append(scheme).append("://").append(host).append(path)
                if (query != null) append('?').append(query)
            }
        } catch (_: Exception) {
            resolved.substringBefore('#')
        }
    }

    /** Resolves relative, protocol-relative and absolute hrefs. */
    fun resolve(href: String, baseUrl: String?): String? {
        val h = href.trim()
        if (h.isEmpty() || h.startsWith("javascript:", true) || h.startsWith("#")) return null
        if (h.startsWith("//")) return "https:$h"
        if (h.startsWith("http://", true)) return "https://" + h.substring(7)
        if (h.startsWith("https://", true)) return h
        val base = baseUrl?.let { if (it.startsWith("//")) "https:$it" else it }
        return try {
            if (base != null) URI(base).resolve(h).toString() else GovJobsSelectors.SITE_ORIGIN + if (h.startsWith("/")) h else "/$h"
        } catch (_: Exception) {
            GovJobsSelectors.SITE_ORIGIN + if (h.startsWith("/")) h else "/$h"
        }
    }

    private fun canonicalQuery(rawQuery: String?): String? {
        if (rawQuery.isNullOrBlank()) return null
        val kept = rawQuery.split('&')
            .mapNotNull { part ->
                if (part.isBlank()) return@mapNotNull null
                val idx = part.indexOf('=')
                val name = if (idx >= 0) part.substring(0, idx) else part
                val value = if (idx >= 0) part.substring(idx + 1) else ""
                val decodedName = decode(name)
                if (decodedName.lowercase() in TRACKING_PARAMS) null else decodedName to decode(value)
            }
            .sortedWith(compareBy({ it.first }, { it.second }))
        if (kept.isEmpty()) return null
        return kept.joinToString("&") { (n, v) ->
            if (v.isEmpty()) encode(n) else encode(n) + "=" + encode(v)
        }
    }

    /** Reads a query parameter without depending on android.net.Uri (keeps the parser JVM-testable). */
    fun queryParam(url: String, name: String): String? {
        val q = url.substringAfter('?', "")
        if (q.isEmpty()) return null
        for (part in q.split('&')) {
            val idx = part.indexOf('=')
            val n = if (idx >= 0) part.substring(0, idx) else part
            if (decode(n).equals(name, ignoreCase = true)) {
                return if (idx >= 0) decode(part.substring(idx + 1)) else ""
            }
        }
        return null
    }

    fun offsetOf(url: String): Int = queryParam(url, GovJobsSelectors.OFFSET_PARAM)?.toIntOrNull() ?: 0

    /**
     * Some GovJobs URLs embed a YYYYMMDD date. It is exposed purely as a hint and is never used for
     * identity or for new-detection, because many offers do not carry it.
     */
    fun dateHint(url: String?): String? {
        if (url == null) return null
        val path = url.substringBefore('?')
        val m = DATE_IN_PATH.find(path) ?: return null
        val (y, mo, d) = m.destructured
        val month = mo.toInt()
        val day = d.toInt()
        if (month !in 1..12 || day !in 1..31) return null
        return "$y-$mo-$d"
    }

    private fun decode(s: String): String = try {
        URLDecoder.decode(s, "UTF-8")
    } catch (_: Exception) {
        s
    }

    private fun encode(s: String): String = try {
        URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    } catch (_: Exception) {
        s
    }
}
