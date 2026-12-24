package app.xnotifier

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/** Settings for one followed account. Empty `targets` = send to every Telegram target. */
data class AccountCfg(
    val targets: List<String> = emptyList(), // Target.key() values
    val noReplies: Boolean = false,
    val noRetweets: Boolean = false,
    val mediaOnly: Boolean = false,
    val include: String = "", // comma separated; post must contain at least one
    val exclude: String = "", // comma separated; post must contain none
    val sound: Int = 0, // 0 default, 1 silent, 2 ringtone, 3 alarm
    val catchUp: Int = 5, // most posts sent after a gap (the newest ones)
    val everySec: Int = 0, // check this account at most this often; 0 = at every check
    val group: String = "",
    val digest: Boolean = false, // collect posts into the daily digest instead of sending each one
) {
    fun summary(): String {
        val p = ArrayList<String>()
        if (targets.isNotEmpty()) p.add("${targets.size} target" + if (targets.size == 1) "" else "s")
        if (noReplies) p.add("no replies")
        if (noRetweets) p.add("no retweets")
        if (mediaOnly) p.add("media only")
        if (include.isNotBlank()) p.add("keywords")
        if (exclude.isNotBlank()) p.add("blocked words")
        if (group.isNotBlank()) p.add("group $group")
        if (digest) p.add("daily digest")
        if (everySec > 0) p.add("every " + everyText(everySec))
        if (catchUp != 5) p.add("catch-up $catchUp")
        when (sound) {
            1 -> p.add("silent")
            2 -> p.add("ringtone")
            3 -> p.add("alarm")
        }
        return if (p.isEmpty()) "all posts, all targets" else p.joinToString(" · ")
    }

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("cu", catchUp).put("ev", everySec).put("grp", group).put("dg", digest)
        o.put("t", JSONArray(targets))
        o.put("nr", noReplies).put("nrt", noRetweets).put("mo", mediaOnly)
        o.put("inc", include).put("exc", exclude).put("snd", sound)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject?): AccountCfg {
            if (o == null) return AccountCfg()
            val a = o.optJSONArray("t")
            val t = ArrayList<String>()
            if (a != null) for (i in 0 until a.length()) t.add(a.optString(i))
            return AccountCfg(
                t, o.optBoolean("nr"), o.optBoolean("nrt"), o.optBoolean("mo"),
                o.optString("inc", ""), o.optString("exc", ""), o.optInt("snd", 0),
                o.optInt("cu", 5), o.optInt("ev", 0), o.optString("grp", ""), o.optBoolean("dg", false)
            )
        }
    }
}

fun everyText(sec: Int): String = when {
    sec % 86400 == 0 -> "${sec / 86400} d"
    sec % 3600 == 0 -> "${sec / 3600} h"
    else -> "${sec / 60} min"
}

fun Target.key(): String = "$chat|$thread"

fun Tweet.toJson(ts: Long = 0L): JSONObject {
    val o = JSONObject()
    o.put("id", id).put("user", user).put("name", name).put("text", text).put("link", link)
    o.put("images", JSONArray(images)).put("kind", kind)
    o.put("reply", replyTo).put("quote", quote).put("media", hasMedia).put("ts", ts)
    o.put("tr", translation).put("trf", translatedFrom).put("urg", urgent).put("acc", account)
    return o
}

fun tweetFromJson(o: JSONObject): Tweet {
    val a = o.optJSONArray("images")
    val imgs = ArrayList<String>()
    if (a != null) for (i in 0 until a.length()) imgs.add(a.optString(i))
    return Tweet(
        o.optString("id"), o.optString("user"), o.optString("name"), o.optString("text"), o.optString("link"),
        imgs, o.optString("kind", "tweet"), o.optString("reply"), o.optString("quote"), o.optBoolean("media"),
        o.optString("tr"), o.optString("trf"), o.optBoolean("urg"), o.optString("acc")
    )
}

/** "@name", "name" or an x.com / twitter.com / nitter link -> name, or null when it isn't a username. */
fun parseUsername(arg: String): String? {
    var s = arg.trim()
    val m = Regex("(?:twitter\\.com|x\\.com|nitter\\.[a-z.]+)/([A-Za-z0-9_]{1,15})", RegexOption.IGNORE_CASE).find(s)
    if (m != null) s = m.groupValues[1]
    s = s.trimStart('@')
    return if (Regex("^[A-Za-z0-9_]{1,15}$").matches(s)) s else null
}

/** "30", "30m", "3h", "2 days" -> seconds (1 minute to 7 days), or null. */
fun parseInterval(arg: String): Int? {
    val m = Regex("^(\\d{1,5})\\s*([a-z]*)$").find(arg.trim().lowercase()) ?: return null
    val n = m.groupValues[1].toLong()
    val mult = when (m.groupValues[2]) {
        "", "m", "min", "mins", "minute", "minutes" -> 60L
        "h", "hr", "hrs", "hour", "hours" -> 3600L
        "d", "day", "days" -> 86400L
        else -> return null
    }
    val sec = n * mult
    return if (sec in 60..(7 * 86400)) sec.toInt() else null
}

object Filters {
    private fun words(s: String): List<String> =
        s.split(",", "\n").map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    /** Skipped posts still count as seen, so they are never sent later. */
    fun allow(t: Tweet, c: AccountCfg): Boolean {
        if (c.noReplies && t.kind == "reply") return false
        if (c.noRetweets && t.kind == "retweet") return false
        if (c.mediaOnly && !t.hasMedia && t.images.isEmpty()) return false
        val hay = (t.text + " " + t.quote).lowercase()
        val inc = words(c.include)
        if (inc.isNotEmpty() && inc.none { hay.contains(it) }) return false
        val exc = words(c.exclude)
        if (exc.any { hay.contains(it) }) return false
        return true
    }
}

object UrgentWords {
    fun matches(t: Tweet): Boolean {
        val words = Store.urgentWords.split(",", "\n").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        val hay = (t.text + " " + t.quote).lowercase()
        return words.any { hay.contains(it) }
    }
}

object Quiet {
    fun fmt(min: Int): String = String.format(Locale.US, "%02d:%02d", min / 60, min % 60)

    fun active(now: Long = System.currentTimeMillis()): Boolean {
        if (!Store.quietOn) return false
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val s = Store.quietStart
        val e = Store.quietEnd
        return when {
            s == e -> false
            s < e -> m >= s && m < e
            else -> m >= s || m < e
        }
    }
}

/** The last posts that were sent, newest first, so one can be sent again. */
object History {
    const val MAX = 50

    private fun toJson(t: Tweet, ts: Long): JSONObject = t.toJson(ts)

    private fun fromJson(o: JSONObject): Pair<Tweet, Long> = Pair(tweetFromJson(o), o.optLong("ts"))

    @Synchronized
    fun add(t: Tweet) {
        val arr = ArrayList<JSONObject>()
        arr.add(toJson(t, System.currentTimeMillis()))
        try {
            val old = JSONArray(Store.historyRaw.ifEmpty { "[]" })
            for (i in 0 until old.length()) {
                val o = old.getJSONObject(i)
                if (o.optString("id") != t.id) arr.add(o)
            }
        } catch (e: Exception) {
            // ignore a corrupted value
        }
        val out = JSONArray()
        for (o in arr.take(MAX)) out.put(o)
        Store.historyRaw = out.toString()
    }

    @Synchronized
    fun list(): List<Pair<Tweet, Long>> {
        val out = ArrayList<Pair<Tweet, Long>>()
        try {
            val a = JSONArray(Store.historyRaw.ifEmpty { "[]" })
            for (i in 0 until a.length()) out.add(fromJson(a.getJSONObject(i)))
        } catch (e: Exception) {
            // ignore a corrupted value
        }
        return out
    }

    @Synchronized
    fun clear() {
        Store.historyRaw = ""
    }
}

/** Backup of the setup (never the bot token). */
object Backup {
    fun export(): String {
        val root = JSONObject()
        root.put("app", "XNotify").put("version", 1)
        val accs = JSONArray()
        for ((u, last) in Store.accounts()) {
            accs.put(JSONObject().put("user", u).put("last", last).put("cfg", Store.accountCfg(u).toJson()))
        }
        root.put("accounts", accs)
        val tg = JSONArray()
        for (t in Store.targets()) tg.put(JSONObject().put("chat", t.chat).put("thread", t.thread))
        root.put("targets", tg)
        val s = JSONObject()
        s.put("intervalSec", Store.intervalSec).put("sendTelegram", Store.sendTelegram)
        s.put("phoneNotify", Store.phoneNotify).put("fxPreview", Store.fxPreview).put("fxDomain", Store.fxDomain)
        s.put("keepAwake", Store.keepAwake).put("themeMode", Store.themeMode).put("dynamicColors", Store.dynamicColors)
        s.put("secureScreen", Store.secureScreen).put("quietOn", Store.quietOn)
        s.put("quietStart", Store.quietStart).put("quietEnd", Store.quietEnd).put("failAlerts", Store.failAlerts)
        s.put("controlOn", Store.controlOn).put("controlLive", Store.controlLive).put("controlIds", Store.controlIds)
        s.put("nitter", Store.nitterOverride).put("teapot", Store.teapotOverride)
        s.put("autoSources", Store.autoSources).put("discoverUrls", Store.discoverUrls)
        s.put("translateOn", Store.translateOn).put("translateLang", Store.translateLang)
        s.put("template", Store.template).put("mergeThreads", Store.mergeThreads).put("dedupOn", Store.dedupOn)
        s.put("urgentWords", Store.urgentWords).put("postButtons", Store.postButtons).put("digestAt", Store.digestAt)
        root.put("settings", s)
        return root.toString(2)
    }

    /** Replaces accounts, targets and settings with the backup. Returns a short message. */
    fun import(raw: String): String {
        val root = try {
            JSONObject(raw.trim())
        } catch (e: Exception) {
            return "That is not a XNotify backup"
        }
        if (root.optString("app") != "XNotify") return "That is not a XNotify backup"
        val accounts = LinkedHashMap<String, String>()
        val cfgs = LinkedHashMap<String, AccountCfg>()
        val a = root.optJSONArray("accounts") ?: JSONArray()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val u = parseUsername(o.optString("user")) ?: continue
            accounts[u] = o.optString("last", "")
            cfgs[u] = AccountCfg.fromJson(o.optJSONObject("cfg"))
        }
        val targets = ArrayList<Target>()
        val tg = root.optJSONArray("targets") ?: JSONArray()
        for (i in 0 until tg.length()) {
            val o = tg.optJSONObject(i) ?: continue
            val chat = o.optString("chat")
            if (chat.isNotEmpty()) targets.add(Target(chat, o.optLong("thread", 0L)))
        }
        Store.restore(accounts, cfgs, targets)
        val s = root.optJSONObject("settings")
        if (s != null) {
            Store.intervalSec = s.optInt("intervalSec", Store.intervalSec)
            Store.sendTelegram = s.optBoolean("sendTelegram", Store.sendTelegram)
            Store.phoneNotify = s.optBoolean("phoneNotify", Store.phoneNotify)
            Store.fxPreview = s.optBoolean("fxPreview", Store.fxPreview)
            Store.fxDomain = s.optString("fxDomain", Store.fxDomain)
            Store.keepAwake = s.optBoolean("keepAwake", Store.keepAwake)
            Store.themeMode = s.optInt("themeMode", Store.themeMode)
            Store.dynamicColors = s.optBoolean("dynamicColors", Store.dynamicColors)
            Store.secureScreen = s.optBoolean("secureScreen", Store.secureScreen)
            Store.quietOn = s.optBoolean("quietOn", Store.quietOn)
            Store.quietStart = s.optInt("quietStart", Store.quietStart)
            Store.quietEnd = s.optInt("quietEnd", Store.quietEnd)
            Store.failAlerts = s.optBoolean("failAlerts", Store.failAlerts)
            Store.controlOn = s.optBoolean("controlOn", Store.controlOn)
            Store.controlLive = s.optBoolean("controlLive", Store.controlLive)
            Store.controlIds = s.optString("controlIds", Store.controlIds)
            Store.nitterOverride = s.optString("nitter", Store.nitterOverride)
            Store.teapotOverride = s.optString("teapot", Store.teapotOverride)
            Store.autoSources = s.optBoolean("autoSources", Store.autoSources)
            Store.discoverUrls = s.optString("discoverUrls", Store.discoverUrls)
            Store.translateOn = s.optBoolean("translateOn", Store.translateOn)
            Store.translateLang = s.optString("translateLang", Store.translateLang)
            Store.template = s.optInt("template", Store.template)
            Store.mergeThreads = s.optBoolean("mergeThreads", Store.mergeThreads)
            Store.dedupOn = s.optBoolean("dedupOn", Store.dedupOn)
            Store.urgentWords = s.optString("urgentWords", Store.urgentWords)
            Store.postButtons = s.optBoolean("postButtons", Store.postButtons)
            Store.digestAt = s.optInt("digestAt", Store.digestAt)
        }
        return "Restored ${accounts.size} account(s) and ${targets.size} target(s). The bot token is not part of a backup."
    }
}
