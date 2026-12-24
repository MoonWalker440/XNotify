package app.xnotifier

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Several posts a person makes in a row as replies to themselves become one message. */
object Threads {
    /** items must be oldest first. The merged post keeps the newest id, so "last seen" still moves forward. */
    fun merge(items: List<Tweet>): List<Tweet> {
        val out = ArrayList<Tweet>()
        var group = ArrayList<Tweet>()
        for (t in items) {
            val selfReply = t.kind == "reply" && t.replyTo.equals(t.user, ignoreCase = true)
            if (selfReply && group.isNotEmpty() && group.last().user.equals(t.user, ignoreCase = true)) {
                group.add(t)
            } else {
                if (group.isNotEmpty()) out.add(combine(group))
                group = ArrayList()
                group.add(t)
            }
        }
        if (group.isNotEmpty()) out.add(combine(group))
        return out
    }

    private fun combine(g: List<Tweet>): Tweet {
        if (g.size == 1) return g[0]
        val first = g[0]
        val last = g.last()
        val n = g.size
        val text = g.withIndex().joinToString("\n\n") { (i, t) -> "(${i + 1}/$n) " + t.text }
        return first.copy(
            id = last.id,
            text = text,
            images = g.flatMap { it.images }.distinct(),
            hasMedia = g.any { it.hasMedia },
            quote = g.firstOrNull { it.quote.isNotEmpty() }?.quote ?: "",
        )
    }
}

/** The same text from two accounts within a few minutes (for example a retweet) is sent only once. */
object Dedup {
    const val WINDOW_MS = 15 * 60_000L

    fun norm(s: String): String =
        s.lowercase().replace(Regex("https?://\\S+"), "").replace(Regex("\\s+"), " ").trim()

    @Synchronized
    fun isDuplicate(t: Tweet, now: Long = System.currentTimeMillis()): Boolean {
        val n = norm(t.text)
        if (n.length < 20) return false
        val h = n.hashCode().toString()
        val keep = ArrayList<JSONObject>()
        var dup = false
        try {
            val a = JSONArray(Store.recentRaw.ifEmpty { "[]" })
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                if (now - o.optLong("ts") > WINDOW_MS) continue
                keep.add(o)
                if (o.optString("h") == h && !o.optString("u").equals(t.user, ignoreCase = true)) dup = true
            }
        } catch (e: Exception) {
            // ignore a corrupted value
        }
        if (!dup) keep.add(JSONObject().put("h", h).put("u", t.user).put("ts", now))
        val out = JSONArray()
        for (o in keep.takeLast(80)) out.put(o)
        Store.recentRaw = out.toString()
        return dup
    }
}

/** Posts that could not be sent to some Telegram targets wait here and are retried at the next check. */
object Outbox {
    private const val MAX = 100
    private const val MAX_AGE_MS = 48 * 3600_000L

    class Item(val tweet: Tweet, val failed: List<String>, val ts: Long)

    @Synchronized
    fun list(): List<Item> {
        val out = ArrayList<Item>()
        try {
            val a = JSONArray(Store.outboxRaw.ifEmpty { "[]" })
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val f = o.optJSONArray("f")
                val keys = ArrayList<String>()
                if (f != null) for (k in 0 until f.length()) keys.add(f.optString(k))
                out.add(Item(tweetFromJson(o.getJSONObject("t")), keys, o.optLong("ts")))
            }
        } catch (e: Exception) {
            // ignore a corrupted value
        }
        return out
    }

    @Synchronized
    private fun save(items: List<Item>) {
        val a = JSONArray()
        for (it in items.takeLast(MAX)) {
            a.put(JSONObject().put("t", it.tweet.toJson()).put("f", JSONArray(it.failed)).put("ts", it.ts))
        }
        Store.outboxRaw = if (items.isEmpty()) "" else a.toString()
    }

    @Synchronized
    fun add(t: Tweet, failed: List<Target>, now: Long = System.currentTimeMillis()) {
        if (failed.isEmpty()) return
        val l = list().toMutableList()
        l.add(Item(t, failed.map { it.key() }, now))
        save(l)
    }

    fun size(): Int = list().size

    /** Forget waiting posts of an account that is no longer followed. */
    @Synchronized
    fun removeUser(user: String) {
        val l = list()
        fun mine(t: Tweet) = t.account.ifEmpty { t.user }.equals(user, ignoreCase = true)
        if (l.any { mine(it.tweet) }) save(l.filter { !mine(it.tweet) })
    }

    /** Tries the waiting posts again, oldest first. Stops at the first failure (probably no connection). */
    fun flush(ctx: Context, now: Long = System.currentTimeMillis()): Int {
        val items = list().filter { now - it.ts < MAX_AGE_MS }
        if (items.isEmpty()) {
            if (Store.outboxRaw.isNotEmpty()) save(emptyList())
            return 0
        }
        val keep = ArrayList<Item>()
        var sent = 0
        var stopped = false
        for (it in items) {
            if (stopped) {
                keep.add(it)
                continue
            }
            val all = Store.targets()
            val targets = all.filter { t -> it.failed.contains(t.key()) }
            if (targets.isEmpty()) continue // those targets were removed, drop the post
            if (Store.resolveAccount(it.tweet.account.ifEmpty { it.tweet.user }) == null) continue // account was removed, drop the post
            val r = Sender.deliver(ctx, it.tweet, targets, record = false, phone = false)
            if (r.failed.isEmpty()) {
                sent++
            } else {
                keep.add(Item(it.tweet, r.failed.map { f -> f.key() }, it.ts))
                stopped = true
            }
        }
        save(keep)
        if (sent > 0) AppLog.add("Sent $sent queued post(s)")
        return sent
    }
}

/** Posts of accounts set to "daily digest" are collected and sent as one message per day. */
object Digest {
    private const val MAX = 300

    @Synchronized
    fun list(): List<Tweet> {
        val out = ArrayList<Tweet>()
        try {
            val a = JSONArray(Store.digestRaw.ifEmpty { "[]" })
            for (i in 0 until a.length()) out.add(tweetFromJson(a.getJSONObject(i)))
        } catch (e: Exception) {
            // ignore a corrupted value
        }
        return out
    }

    @Synchronized
    fun add(t: Tweet) {
        val l = (list() + t).takeLast(MAX)
        val a = JSONArray()
        for (x in l) a.put(x.toJson())
        Store.digestRaw = a.toString()
    }

    @Synchronized
    fun clear() {
        Store.digestRaw = ""
    }

    /** Forget collected posts of an account that is no longer followed. */
    @Synchronized
    fun removeUser(user: String) {
        val l = list()
        fun mine(t: Tweet) = t.account.ifEmpty { t.user }.equals(user, ignoreCase = true)
        if (l.none { mine(it) }) return
        val a = JSONArray()
        for (x in l) if (!mine(x)) a.put(x.toJson())
        Store.digestRaw = if (a.length() == 0) "" else a.toString()
    }

    private fun snippet(t: Tweet): String {
        val s = t.text.replace(Regex("\\s+"), " ").trim().ifEmpty { "(media post)" }
        return if (s.length > 140) s.substring(0, 140) + "…" else s
    }

    /** One or more Telegram messages (HTML), each under the size limit. */
    fun chunks(items: List<Tweet>): List<String> {
        if (items.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val head = "<b>📰 Daily digest</b> · ${items.size} post" + (if (items.size == 1) "" else "s")
        var cur = StringBuilder(head)
        for (t in items) {
            val line = "\n\n<b>@" + Fmt.esc(t.user) + "</b> " + Fmt.esc(snippet(t)) + " <a href=\"" + t.link + "\">↗</a>"
            if (cur.length + line.length > 3800) {
                out.add(cur.toString())
                cur = StringBuilder("<b>📰 Daily digest</b> (continued)")
            }
            cur.append(line)
        }
        out.add(cur.toString())
        return out
    }

    fun today(now: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))

    fun isDue(now: Long = System.currentTimeMillis()): Boolean {
        if (Store.digestDay == today(now)) return false
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE) >= Store.digestAt
    }

    /** Sends the collected posts. Returns how many posts it covered. */
    fun send(ctx: Context): Int {
        val followed = Store.accounts()
        val items = list().filter { Store.resolveAccount(it.account.ifEmpty { it.user }) != null }
        if (items.isEmpty()) {
            clear()
            return 0
        }
        val byTarget = LinkedHashMap<String, Pair<Target, ArrayList<Tweet>>>()
        for (t in items) {
            for (target in Sender.targetsFor(Store.accountCfg(t.account.ifEmpty { t.user }))) {
                byTarget.getOrPut(target.key()) { Pair(target, ArrayList()) }.second.add(t)
            }
        }
        val token = Store.botToken
        var ok = !(Store.sendTelegram && token.isNotEmpty() && byTarget.isNotEmpty())
        if (!ok) {
            for ((target, l) in byTarget.values) {
                for (msg in chunks(l)) {
                    val err = Tg.sendText(token, target, msg)
                    if (err == null) ok = true else AppLog.add("Digest to ${target.chat}: $err")
                }
            }
        }
        if (!ok) return 0 // nothing got through: keep the posts and try at the next check
        if (Store.phoneNotify) {
            val accounts = items.map { it.user }.distinct().size
            Phone.alert(ctx, 3, "XNotify daily digest", "${items.size} post(s) from $accounts account(s)")
        }
        for (t in items) Stats.record(t.user)
        clear()
        Store.digestDay = today()
        AppLog.add("Daily digest sent (${items.size} posts)")
        return items.size
    }

    fun sendIfDue(ctx: Context): Int {
        if (!isDue() || list().isEmpty()) return 0
        return send(ctx)
    }
}

/** How many posts were sent: per day and per account. */
object Stats {
    private fun day(now: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))

    @Synchronized
    private fun load(): JSONObject = try {
        JSONObject(Store.statsRaw.ifEmpty { "{}" })
    } catch (e: Exception) {
        JSONObject()
    }

    @Synchronized
    fun record(user: String, now: Long = System.currentTimeMillis()) {
        val root = load()
        val days = root.optJSONObject("days") ?: JSONObject()
        val tot = root.optJSONObject("tot") ?: JSONObject()
        val d = day(now)
        val today = days.optJSONObject(d) ?: JSONObject()
        today.put(user, today.optInt(user, 0) + 1)
        days.put(d, today)
        tot.put(user, tot.optInt(user, 0) + 1)
        // keep 30 days
        val keep = HashSet<String>()
        for (i in 0 until 30) keep.add(day(now - i * 86_400_000L))
        val it = days.keys()
        while (it.hasNext()) {
            val k = it.next()
            if (!keep.contains(k)) days.remove(k)
        }
        root.put("days", days).put("tot", tot)
        Store.statsRaw = root.toString()
    }

    /** Posts per day for the last n days, oldest first. */
    fun perDay(n: Int, now: Long = System.currentTimeMillis()): List<Pair<String, Int>> {
        val days = load().optJSONObject("days") ?: JSONObject()
        val out = ArrayList<Pair<String, Int>>()
        for (i in n - 1 downTo 0) {
            val k = day(now - i * 86_400_000L)
            val o = days.optJSONObject(k)
            var sum = 0
            if (o != null) {
                val it = o.keys()
                while (it.hasNext()) sum += o.optInt(it.next(), 0)
            }
            out.add(Pair(k, sum))
        }
        return out
    }

    /** All-time posts per account, most first. */
    fun totals(): List<Pair<String, Int>> {
        val tot = load().optJSONObject("tot") ?: return emptyList()
        val out = ArrayList<Pair<String, Int>>()
        val it = tot.keys()
        while (it.hasNext()) {
            val k = it.next()
            out.add(Pair(k, tot.optInt(k, 0)))
        }
        return out.sortedByDescending { it.second }
    }

    @Synchronized
    fun clear() {
        Store.statsRaw = ""
    }
}

/** Optional translation of posts, using Google's free translate endpoint. The post text is sent to Google. */
object Translate {
    /** Returns (detected language, translated text), or null when nothing needs translating. */
    fun parse(resp: String, original: String, to: String): Pair<String, String>? {
        val arr = try {
            JSONArray(resp)
        } catch (e: Exception) {
            return null
        }
        val parts = arr.optJSONArray(0) ?: return null
        val sb = StringBuilder()
        for (i in 0 until parts.length()) sb.append(parts.optJSONArray(i)?.optString(0) ?: "")
        val translated = sb.toString().trim()
        val lang = arr.optString(2).lowercase()
        if (translated.isEmpty() || lang.isEmpty() || lang == to.lowercase() || lang.startsWith(to.lowercase() + "-")) return null
        if (translated.equals(original.trim(), ignoreCase = true)) return null
        return Pair(lang, translated)
    }

    fun translate(text: String, to: String): Pair<String, String>? {
        val clean = text.trim()
        if (clean.length < 3) return null
        return try {
            val q = URLEncoder.encode(clean.take(1500), "UTF-8")
            val body = Http.get(
                "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=${URLEncoder.encode(to, "UTF-8")}&dt=t&q=$q",
                8_000
            )
            parse(body, clean, to)
        } catch (e: Exception) {
            null
        }
    }
}
