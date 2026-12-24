package app.xnotifier

import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

data class Tweet(
    val id: String,
    val user: String,
    val name: String,
    val text: String,
    val link: String,
    val images: List<String>,
    val kind: String, // tweet | retweet | reply
    val replyTo: String = "", // user this post answers, without @
    val quote: String = "", // text of a quoted post
    val hasMedia: Boolean = false,
    val translation: String = "", // filled in when translation is on
    val translatedFrom: String = "",
    val urgent: Boolean = false, // matched one of the urgent words
    val account: String = "", // the FOLLOWED account this came from (the author can differ: retweets, other letter case)
) {
    val num: Long get() = id.toLongOrNull() ?: 0L
}

class StatusError(val code: Int) : IOException("HTTP $code")
class BadResponse : Exception("bad/blocked response")

object Http {
    const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    fun get(url: String, timeoutMs: Int): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept-Language", "en")
            val code = c.responseCode
            if (code != 200) throw StatusError(code)
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}

private fun JSONObject.str(key: String): String {
    val v = opt(key)
    return if (v == null || v == JSONObject.NULL) "" else v.toString()
}

// ------------------------------------------------------------------ text helpers

private val reEntity = Regex("&(#[xX][0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);")
private val reBreak = Regex("<\\s*(?:br|/p|/div|/blockquote|hr)\\s*/?>", RegexOption.IGNORE_CASE)
private val reBlock = Regex("<\\s*(?:p|div|blockquote)(?:\\s[^>]*)?>", RegexOption.IGNORE_CASE)
private val reImg = Regex("<img[^>]*\\ssrc=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
private val reTag = Regex("<[^>]*>")
private val reManyNl = Regex("\n{3,}")
private val reStatus = Regex("/status/(\\d+)")
private val reQuoteBlock = Regex("<blockquote[^>]*>(.*?)</blockquote>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
private val reRepTitle = Regex("^R to @([A-Za-z0-9_]+)")

private fun codePoint(n: Int?, original: String): String =
    if (n != null && Character.isValidCodePoint(n)) String(Character.toChars(n)) else original

fun unescape(s: String): String = reEntity.replace(s) { m ->
    val e = m.groupValues[1]
    when {
        e.startsWith("#x") || e.startsWith("#X") -> codePoint(e.substring(2).toIntOrNull(16), m.value)
        e.startsWith("#") -> codePoint(e.substring(1).toIntOrNull(), m.value)
        e == "amp" -> "&"
        e == "lt" -> "<"
        e == "gt" -> ">"
        e == "quot" -> "\""
        e == "apos" -> "'"
        e == "nbsp" -> " "
        else -> m.value
    }
}

/** HTML snippet -> plain text, plus the image URLs found in it. */
fun htmlToText(raw: String): Pair<String, List<String>> {
    val imgs = reImg.findAll(raw).map { unescape(it.groupValues[1]) }.toList()
    var s = reBreak.replace(raw, "\n")
    s = reBlock.replace(s, "\n")
    s = reTag.replace(s, "")
    s = unescape(s)
    s = reManyNl.replace(s, "\n\n")
    return Pair(s.trim(), imgs)
}

// ------------------------------------------------------------------ Nitter RSS

fun parseRss(xml: String, username: String, instance: String): List<Tweet> {
    val p = Xml.newPullParser()
    p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    p.setInput(StringReader(xml))
    var sawChannel = false
    var inItem = false
    var channelTitle = ""
    var title = ""
    var link = ""
    var guid = ""
    var desc = ""
    var creator = ""
    val out = ArrayList<Tweet>()
    var ev = p.eventType
    while (ev != XmlPullParser.END_DOCUMENT) {
        if (ev == XmlPullParser.START_TAG) {
            when (p.name) {
                "channel" -> sawChannel = true
                "item" -> {
                    inItem = true
                    title = ""
                    link = ""
                    guid = ""
                    desc = ""
                    creator = ""
                }
                "title" -> {
                    val t = p.nextText()
                    if (inItem) title = t else if (channelTitle.isEmpty()) channelTitle = t
                }
                "link" -> if (inItem) link = p.nextText()
                "guid" -> if (inItem) guid = p.nextText()
                "description" -> if (inItem) desc = p.nextText()
                "dc:creator" -> if (inItem) creator = p.nextText()
            }
        } else if (ev == XmlPullParser.END_TAG && p.name == "item") {
            inItem = false
            val m = reStatus.find(link) ?: reStatus.find(guid)
            if (m != null) {
                val id = m.groupValues[1]
                val qm = reQuoteBlock.find(desc)
                val quote = qm?.let { htmlToText(it.groupValues[1]).first } ?: ""
                val mainDesc = if (qm != null) desc.replace(qm.value, "") else desc
                val (text0, imgs) = htmlToText(mainDesc)
                val text = text0.ifEmpty { title.trim() }
                val t = title.trim()
                val replyTo = reRepTitle.find(t)?.groupValues?.get(1) ?: ""
                val kind = when {
                    t.startsWith("RT by") -> "retweet"
                    t.startsWith("R to") -> "reply"
                    else -> "tweet"
                }
                val author = creator.trim().removePrefix("@").ifEmpty { username }
                val name = if (channelTitle.contains(" / ")) channelTitle.substringBefore(" / ").trim() else username
                val images = imgs.take(1).map { if (it.startsWith("/")) instance + it else it }
                out.add(
                    Tweet(
                        id, author, name, text, "https://x.com/$author/status/$id", images, kind,
                        replyTo, quote, imgs.isNotEmpty()
                    )
                )
            }
        }
        ev = p.next()
    }
    if (!sawChannel) throw BadResponse()
    return out.sortedByDescending { it.num }
}

// ------------------------------------------------------------------ Teapawt/Teapot profile pages (no RSS)

private val reItem = Regex("<div class=\"timeline-item\\b[^>]*>")
private val reTweetLink = Regex("href=\"/([A-Za-z0-9_]+)/status/(\\d+)")
private val reContent = Regex("<div class=\"tweet-content[^\"]*\"[^>]*>(.*?)</div>", RegexOption.DOT_MATCHES_ALL)
private val reFullname = Regex("class=\"fullname\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
private val reStill = Regex("class=\"still-image\"[^>]*href=\"([^\"]+)\"")
private val reQuoteText = Regex("<div class=\"quote-text\"[^>]*>(.*?)</div>", RegexOption.DOT_MATCHES_ALL)
private val reReplying = Regex("<div class=\"replying-to\"[^>]*>(.*?)</div>", RegexOption.DOT_MATCHES_ALL)
private val reAt = Regex("@([A-Za-z0-9_]+)")

/** Reads a Nitter/Teapot-style profile page. Markup follows Nitter's class names. */
fun parseTimelineHtml(page: String, instance: String): List<Tweet> {
    val chunks = reItem.split(page).drop(1)
    val out = LinkedHashMap<String, Tweet>()
    for (ch in chunks) {
        val m = reTweetLink.find(ch) ?: continue
        val author = m.groupValues[1]
        val id = m.groupValues[2]
        if (out.containsKey(id)) continue
        val text = reContent.find(ch)?.let { htmlToText(it.groupValues[1]).first } ?: ""
        val name = reFullname.find(ch)?.let { htmlToText(it.groupValues[1]).first }
            ?.takeIf { it.isNotEmpty() } ?: author
        val images = reStill.find(ch)?.let {
            val u = unescape(it.groupValues[1])
            listOf(if (u.startsWith("/")) instance + u else u)
        } ?: emptyList()
        val kind = when {
            ch.contains("class=\"retweet-header\"") -> "retweet"
            ch.contains("class=\"replying-to\"") -> "reply"
            else -> "tweet"
        }
        val replyTo = reReplying.find(ch)?.let { reAt.find(htmlToText(it.groupValues[1]).first)?.groupValues?.get(1) } ?: ""
        val quote = reQuoteText.find(ch)?.let { htmlToText(it.groupValues[1]).first } ?: ""
        val media = images.isNotEmpty() || ch.contains("class=\"attachments") || ch.contains("gallery-video")
        out[id] = Tweet(id, author, name, text, "https://x.com/$author/status/$id", images, kind, replyTo, quote, media)
    }
    if (out.isEmpty()) throw BadResponse()
    return out.values.sortedByDescending { it.num }
}

// ------------------------------------------------------------------ X embed timeline (no login)

private fun walkTweets(o: Any?, found: MutableMap<String, JSONObject>) {
    if (o is JSONObject) {
        val id = o.str("id_str")
        if (id.isNotEmpty() && o.optJSONObject("user") != null && (o.has("full_text") || o.has("text"))) {
            found[id] = o
            return // don't descend: avoids reading quoted tweets as separate posts
        }
        val keys = o.keys()
        while (keys.hasNext()) {
            walkTweets(o.opt(keys.next()), found)
        }
    } else if (o is JSONArray) {
        for (i in 0 until o.length()) {
            walkTweets(o.opt(i), found)
        }
    }
}

fun parseSyndication(root: Any?, username: String): List<Tweet> {
    val found = LinkedHashMap<String, JSONObject>()
    walkTweets(root, found)
    val out = ArrayList<Tweet>()
    for ((id, o) in found) {
        val rt = o.optJSONObject("retweeted_status")
        val src = rt ?: o
        var text = src.str("full_text").ifEmpty { src.str("text") }
        val ent = src.optJSONObject("entities")
        val urls = ent?.optJSONArray("urls")
        if (urls != null) {
            for (i in 0 until urls.length()) {
                val u = urls.optJSONObject(i) ?: continue
                val sh = u.str("url")
                if (sh.isNotEmpty()) text = text.replace(sh, u.str("expanded_url").ifEmpty { sh })
            }
        }
        val media = src.optJSONObject("extended_entities")?.optJSONArray("media") ?: ent?.optJSONArray("media")
        val images = ArrayList<String>()
        if (media != null) {
            for (i in 0 until media.length()) {
                val md = media.optJSONObject(i) ?: continue
                val sh = md.str("url")
                if (sh.isNotEmpty()) text = text.replace(sh, "")
                val img = md.str("media_url_https")
                if (img.isNotEmpty() && images.isEmpty()) images.add(img)
            }
        }
        text = unescape(text).trim()
        var kind = "tweet"
        if (rt != null) {
            kind = "retweet"
            text = "@" + (rt.optJSONObject("user")?.str("screen_name") ?: "") + ": " + text
        } else if (o.str("in_reply_to_status_id_str").isNotEmpty()) {
            kind = "reply"
        }
        val replyTo = if (rt == null) o.str("in_reply_to_screen_name") else ""
        val qs = o.optJSONObject("quoted_status")
        val quote = if (qs != null) {
            val qt = unescape(qs.str("full_text").ifEmpty { qs.str("text") }).trim()
            val qu = qs.optJSONObject("user")?.str("screen_name").orEmpty()
            if (qt.isEmpty()) "" else if (qu.isEmpty()) qt else "@$qu: $qt"
        } else ""
        val u = o.optJSONObject("user")
        val scr = u?.str("screen_name").orEmpty().ifEmpty { username }
        val nm = u?.str("name").orEmpty().ifEmpty { scr }
        out.add(
            Tweet(
                id, scr, nm, text, "https://x.com/$scr/status/$id", images, kind,
                replyTo, quote, media != null && media.length() > 0
            )
        )
    }
    if (out.isEmpty()) throw BadResponse()
    return out.sortedByDescending { it.num }
}

// ------------------------------------------------------------------ source selection

fun shortErr(e: Throwable): String = when (e) {
    is StatusError -> "HTTP ${e.code}"
    is BadResponse, is XmlPullParserException, is org.json.JSONException -> "bad/blocked response"
    is SocketTimeoutException -> "timeout"
    is IOException -> "unreachable"
    else -> "error"
}

object Engine {
    const val COOLDOWN_MS = 10 * 60 * 1000L

    // Nitter RSS instances (most are dead or rate-limited in 2026; the app skips failing ones for a while)
    val defaultNitter = listOf(
        "https://nitter.mizuki.st",
        "https://nitter.mie.foundation",
        "https://nitter.tiekoetter.com",
        "https://xnologin.com",
        "https://nitter.meowing.monster",
        "https://nitter.xitter.cc",
        "https://shi.meowing.de",
        "https://nitter.privacyredirect.com",
        "https://nuku.trabun.org",
        "https://nitter.catsarch.com",
        "https://nitter.poast.org",
    )

    // Teapawt/Teapot frontends from d420.net: no RSS, so the profile page is read instead
    val defaultTeapot = listOf(
        "https://teapawt.org",
        "https://teapawt.net",
        "https://teapaw.org",
        "https://nitter.cf",
        "https://xitter.cf",
        "https://nitter.gq",
        "https://xitter.gq",
    )

    class Source(val label: String, val fetch: () -> List<Tweet>)

    private val badUntil = HashMap<String, Long>()
    private var badLoaded = false

    private fun loadBad() { // call with badUntil locked
        if (badLoaded) return
        badLoaded = true
        for (part in Store.badRaw.split(";")) {
            val kv = part.split("=")
            if (kv.size == 2) kv[1].toLongOrNull()?.let { badUntil[kv[0]] = it }
        }
    }

    private fun saveBad() { // call with badUntil locked
        val now = System.currentTimeMillis()
        Store.badRaw = badUntil.filter { it.value > now }.entries.joinToString(";") { it.key + "=" + it.value }
    }

    /** The Nitter RSS instances: yours or the built-in ones, plus the ones the daily update found. */
    fun nitterList(): List<String> {
        val base = parseList(Store.nitterOverride, defaultNitter)
        val have = base.map { it.lowercase() }.toSet()
        return base + Store.discovered().filter { !have.contains(it.lowercase()) }
    }

    /** True when an instance returns a real feed (used by the daily source update). */
    fun probeRss(inst: String, user: String = "NASA"): Boolean = try {
        fetchRss(inst.trimEnd('/'), user).isNotEmpty()
    } catch (e: Exception) {
        false
    }

    private fun parseList(s: String, def: List<String>): List<String> {
        val l = s.split(",", "\n", " ").map { it.trim().trimEnd('/') }.filter { it.startsWith("http") }
        return if (l.isEmpty()) def else l
    }

    private fun host(u: String): String = try {
        URL(u).host
    } catch (e: Exception) {
        u
    }

    private fun fetchRss(inst: String, user: String): List<Tweet> =
        parseRss(Http.get("$inst/$user/rss", 10_000), user, inst)

    private fun fetchHtml(inst: String, user: String): List<Tweet> =
        parseTimelineHtml(Http.get("$inst/$user", 12_000), inst)

    private fun fetchSyndication(user: String): List<Tweet> {
        val page = Http.get("https://syndication.twitter.com/srv/timeline-profile/screen-name/$user", 12_000)
        val m = Regex("<script id=\"__NEXT_DATA__\"[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL).find(page)
            ?: throw BadResponse()
        return parseSyndication(JSONObject(m.groupValues[1]), user)
    }

    /**
     * Sources in the order they are tried: last-known-good first, then the RSS instances in random
     * order, then the Teapawt page readers, X's embed last. Sources that failed recently are skipped
     * unless all is true or nothing else is left.
     */
    fun sources(user: String, all: Boolean): List<Source> {
        val out = ArrayList<Source>()
        for (i in nitterList().shuffled()) {
            out.add(Source(host(i)) { fetchRss(i, user) })
        }
        for (i in parseList(Store.teapotOverride, defaultTeapot).shuffled()) {
            out.add(Source(host(i)) { fetchHtml(i, user) })
        }
        out.add(Source("x-embed") { fetchSyndication(user) })
        // best first: sources that worked most often recently, then the rest; ties stay in the shuffled order
        val best = Store.best
        val health = healthMap()
        val teapots = parseList(Store.teapotOverride, defaultTeapot).map { host(it) }.toSet()
        fun rank(s: Source): Double {
            val o = health.optJSONObject(s.label)
            val ok = o?.optDouble("okN", 0.0) ?: 0.0
            val err = o?.optDouble("errN", 0.0) ?: 0.0
            val type = if (s.label == "x-embed") 0.0 else if (teapots.contains(s.label)) 0.02 else 0.03
            return (ok + 0.5) / (ok + err + 1.0) + type + (if (s.label == best) 0.1 else 0.0)
        }
        val sorted = out.sortedByDescending { rank(it) }
        if (all) return sorted
        val now = System.currentTimeMillis()
        val usable = synchronized(badUntil) {
            loadBad()
            sorted.filter { (badUntil[it.label] ?: 0L) <= now }
        }
        // everything is cooling down: probe just a few instead of hammering all of them
        return if (usable.isEmpty()) sorted.take(3) else usable
    }

    // ---- source health: when each source last worked / failed (shown on the "Source health" page)

    class Health(val okAt: Long, val err: String, val errAt: Long)

    @Synchronized
    private fun healthMap(): JSONObject = try {
        JSONObject(Store.healthRaw.ifEmpty { "{}" })
    } catch (e: Exception) {
        JSONObject()
    }

    @Synchronized
    private fun recordOk(label: String) {
        val m = healthMap()
        val o = m.optJSONObject(label) ?: JSONObject()
        o.put("ok", System.currentTimeMillis())
        o.put("okN", o.optDouble("okN", 0.0) * 0.9 + 1.0).put("errN", o.optDouble("errN", 0.0) * 0.9)
        m.put(label, o)
        Store.healthRaw = m.toString()
    }

    @Synchronized
    private fun recordErr(label: String, err: String) {
        val m = healthMap()
        val o = m.optJSONObject(label) ?: JSONObject()
        o.put("err", err).put("errAt", System.currentTimeMillis())
        o.put("errN", o.optDouble("errN", 0.0) * 0.9 + 1.0).put("okN", o.optDouble("okN", 0.0) * 0.9)
        m.put(label, o)
        Store.healthRaw = m.toString()
    }

    /** Share of recent requests that worked, per source that has been tried (0..100), best first. */
    fun successRates(): List<Pair<String, Int>> {
        val m = healthMap()
        val out = ArrayList<Pair<String, Int>>()
        val it = m.keys()
        while (it.hasNext()) {
            val k = it.next()
            val o = m.optJSONObject(k) ?: continue
            val ok = o.optDouble("okN", 0.0)
            val err = o.optDouble("errN", 0.0)
            if (ok + err < 0.5) continue
            out.add(Pair(k, Math.round(100.0 * ok / (ok + err)).toInt()))
        }
        return out.sortedByDescending { it.second }
    }

    /** Every source label with what is known about it, in display order. */
    fun healthList(): List<Triple<String, Health?, Long>> {
        val labels = ArrayList<String>()
        for (i in nitterList()) labels.add(host(i))
        for (i in parseList(Store.teapotOverride, defaultTeapot)) labels.add(host(i))
        labels.add("x-embed")
        val m = healthMap()
        val now = System.currentTimeMillis()
        val cooling = synchronized(badUntil) {
            loadBad()
            badUntil.toMap()
        }
        return labels.distinct().map { l ->
            val o = m.optJSONObject(l)
            val h = if (o == null) null else Health(o.optLong("ok", 0L), o.optString("err", ""), o.optLong("errAt", 0L))
            Triple(l, h, (cooling[l] ?: 0L).let { if (it > now) it else 0L })
        }
    }

    private fun markBad(label: String) {
        synchronized(badUntil) {
            loadBad()
            badUntil[label] = System.currentTimeMillis() + COOLDOWN_MS
            saveBad()
        }
    }

    /** Tries sources until one works. Returns tweets newest first (never empty) or throws. */
    fun fetchFeed(user: String, deadline: Long = Long.MAX_VALUE): List<Tweet> {
        val errs = ArrayList<String>()
        for (s in sources(user, false)) {
            if (System.currentTimeMillis() > deadline) {
                errs.add("time budget used up")
                break
            }
            try {
                val t = s.fetch()
                if (t.isNotEmpty()) {
                    synchronized(badUntil) {
                        loadBad()
                        badUntil.remove(s.label)
                        saveBad()
                    }
                    Store.best = s.label
                    recordOk(s.label)
                    return t
                }
                errs.add("${s.label}: empty")
                recordErr(s.label, "empty")
                markBad(s.label)
            } catch (e: Exception) {
                errs.add("${s.label}: ${shortErr(e)}")
                recordErr(s.label, shortErr(e))
                markBad(s.label)
            }
        }
        throw IOException(errs.joinToString("; "))
    }

    /** Checks every source once, for the "Test sources" button. */
    fun testAll(user: String, log: (String) -> Unit) {
        for (s in sources(user, true)) {
            try {
                val n = s.fetch().size
                recordOk(s.label)
                log("✅ ${s.label}: $n posts")
            } catch (e: Exception) {
                recordErr(s.label, shortErr(e))
                log("❌ ${s.label}: ${shortErr(e)}")
            }
        }
    }
}
