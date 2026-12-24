package app.xnotifier

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A Telegram destination: channel/group/chat id, plus an optional topic (thread) id. */
data class Target(val chat: String, val thread: Long)

object AppLog {
    private val lines = ArrayList<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    fun add(raw: String) {
        // never let the bot token end up in the log (error messages can contain the request address)
        var s = raw
        val token = Store.botToken
        if (token.length > 8) s = s.replace(token, "***")
        lines.add(0, fmt.format(Date()) + "  " + s) // newest first
        while (lines.size > 80) lines.removeAt(lines.size - 1)
        Store.logRaw = lines.joinToString("\n")
    }

    /** Reload the saved log after the process was restarted (background checks run in fresh processes). */
    @Synchronized
    fun load() {
        lines.clear()
        val raw = Store.logRaw
        if (raw.isNotEmpty()) lines.addAll(raw.split("\n"))
    }

    @Synchronized
    fun clear() {
        lines.clear()
        Store.logRaw = ""
    }

    @Synchronized
    fun text(): String = lines.joinToString("\n")
}

object Store {
    const val DEFAULT_DISCOVER_URLS =
        "https://gist.githubusercontent.com/cmj/7dace466c983e07d4e3b13be4b786c29/raw\n" +
            "https://raw.githubusercontent.com/wiki/zedeus/nitter/Instances.md"

    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        if (!::sp.isInitialized) {
            sp = ctx.applicationContext.getSharedPreferences("xn", Context.MODE_PRIVATE)
        }
    }

    var botToken: String
        get() = sp.getString("token", "") ?: ""
        set(v) {
            sp.edit().putString("token", v.trim()).apply()
        }

    var fxDomain: String
        get() = (sp.getString("fx_domain", "fxtwitter.com") ?: "fxtwitter.com").ifEmpty { "fxtwitter.com" }
        set(v) {
            sp.edit().putString("fx_domain", v.trim().removePrefix("https://").trimEnd('/')).apply()
        }

    var intervalSec: Int
        get() = sp.getInt("interval", 120).coerceAtLeast(60)
        set(v) {
            sp.edit().putInt("interval", v.coerceAtLeast(60)).apply()
        }

    var sendTelegram: Boolean
        get() = sp.getBoolean("send_tg", true)
        set(v) {
            sp.edit().putBoolean("send_tg", v).apply()
        }

    var phoneNotify: Boolean
        get() = sp.getBoolean("phone_notify", true)
        set(v) {
            sp.edit().putBoolean("phone_notify", v).apply()
        }

    var fxPreview: Boolean
        get() = sp.getBoolean("fx_preview", true)
        set(v) {
            sp.edit().putBoolean("fx_preview", v).apply()
        }

    var keepAwake: Boolean
        get() = sp.getBoolean("keep_awake", true)
        set(v) {
            sp.edit().putBoolean("keep_awake", v).apply()
        }

    /** 0 = follow system, 1 = light, 2 = dark (true AMOLED black) */
    var themeMode: Int
        get() = sp.getInt("theme_mode", 0)
        set(v) {
            sp.edit().putInt("theme_mode", v).apply()
        }

    /** Block screenshots and hide the app preview in the recent-apps screen */
    var secureScreen: Boolean
        get() = sp.getBoolean("secure_screen", false)
        set(v) {
            sp.edit().putBoolean("secure_screen", v).apply()
        }

    // ---- quiet hours (minutes after midnight)
    var quietOn: Boolean
        get() = sp.getBoolean("quiet_on", false)
        set(v) {
            sp.edit().putBoolean("quiet_on", v).apply()
        }

    var quietStart: Int
        get() = sp.getInt("quiet_start", 23 * 60)
        set(v) {
            sp.edit().putInt("quiet_start", v.coerceIn(0, 1439)).apply()
        }

    var quietEnd: Int
        get() = sp.getInt("quiet_end", 7 * 60)
        set(v) {
            sp.edit().putInt("quiet_end", v.coerceIn(0, 1439)).apply()
        }

    // ---- alerts when X can't be reached
    var failAlerts: Boolean
        get() = sp.getBoolean("fail_alerts", true)
        set(v) {
            sp.edit().putBoolean("fail_alerts", v).apply()
        }

    var failStreak: Int
        get() = sp.getInt("fail_streak", 0)
        set(v) {
            sp.edit().putInt("fail_streak", v).apply()
        }

    var failAlerted: Boolean
        get() = sp.getBoolean("fail_alerted", false)
        set(v) {
            sp.edit().putBoolean("fail_alerted", v).apply()
        }

    /** Paused from Telegram (/pause): checks are skipped but the app stays alive */
    var paused: Boolean
        get() = sp.getBoolean("paused", false)
        set(v) {
            sp.edit().putBoolean("paused", v).apply()
        }

    // ---- control from Telegram
    var controlOn: Boolean
        get() = sp.getBoolean("control_on", false)
        set(v) {
            sp.edit().putBoolean("control_on", v).apply()
        }

    /** Keep a service running so commands are answered within seconds, whatever the check interval is */
    var controlLive: Boolean
        get() = sp.getBoolean("control_live", false)
        set(v) {
            sp.edit().putBoolean("control_live", v).apply()
        }

    var controlIds: String
        get() = sp.getString("control_ids", "") ?: ""
        set(v) {
            sp.edit().putString("control_ids", v.trim()).apply()
        }

    var ctrlOffset: Long
        get() = sp.getLong("ctrl_offset", 0L)
        set(v) {
            sp.edit().putLong("ctrl_offset", v).apply()
        }

    fun controlIdList(): Set<Long> =
        controlIds.split(",", " ", "\n").mapNotNull { it.trim().toLongOrNull() }.toSet()

    var historyRaw: String
        get() = sp.getString("history", "") ?: ""
        set(v) {
            sp.edit().putString("history", v).apply()
        }

    /** source label -> {ok: millis, err: text, errAt: millis} */
    var healthRaw: String
        get() = sp.getString("health", "") ?: ""
        set(v) {
            sp.edit().putString("health", v).apply()
        }

    // ---- sources: automatic discovery and ranking
    var autoSources: Boolean
        get() = sp.getBoolean("auto_sources", true)
        set(v) {
            sp.edit().putBoolean("auto_sources", v).apply()
        }

    var discAt: Long
        get() = sp.getLong("disc_at", 0L)
        set(v) {
            sp.edit().putLong("disc_at", v).apply()
        }

    /** Instances found by the daily source update (one address per line) */
    var discoveredRaw: String
        get() = sp.getString("discovered", "") ?: ""
        set(v) {
            sp.edit().putString("discovered", v).apply()
        }

    fun discovered(): List<String> = discoveredRaw.split("\n").map { it.trim() }.filter { it.startsWith("http") }

    /** Pages that list Nitter instances (one address per line) */
    var discoverUrls: String
        get() = sp.getString("discover_urls", null) ?: DEFAULT_DISCOVER_URLS
        set(v) {
            sp.edit().putString("discover_urls", v).apply()
        }

    // ---- message options
    var translateOn: Boolean
        get() = sp.getBoolean("translate_on", false)
        set(v) {
            sp.edit().putBoolean("translate_on", v).apply()
        }

    var translateLang: String
        get() = sp.getString("translate_lang", "en") ?: "en"
        set(v) {
            sp.edit().putString("translate_lang", v.trim().lowercase().ifEmpty { "en" }).apply()
        }

    /** 0 = full, 1 = compact, 2 = minimal (link and preview card only) */
    var template: Int
        get() = sp.getInt("template", 0)
        set(v) {
            sp.edit().putInt("template", v).apply()
        }

    var mergeThreads: Boolean
        get() = sp.getBoolean("merge_threads", true)
        set(v) {
            sp.edit().putBoolean("merge_threads", v).apply()
        }

    var dedupOn: Boolean
        get() = sp.getBoolean("dedup_on", true)
        set(v) {
            sp.edit().putBoolean("dedup_on", v).apply()
        }

    var urgentWords: String
        get() = sp.getString("urgent_words", "") ?: ""
        set(v) {
            sp.edit().putString("urgent_words", v).apply()
        }

    /** Buttons under Telegram posts (mute, unfollow); they only work while Telegram control is on */
    var postButtons: Boolean
        get() = sp.getBoolean("post_buttons", false)
        set(v) {
            sp.edit().putBoolean("post_buttons", v).apply()
        }

    /** Time of the daily digest, minutes after midnight */
    var digestAt: Int
        get() = sp.getInt("digest_at", 20 * 60)
        set(v) {
            sp.edit().putInt("digest_at", v.coerceIn(0, 1439)).apply()
        }

    var digestDay: String
        get() = sp.getString("digest_day", "") ?: ""
        set(v) {
            sp.edit().putString("digest_day", v).apply()
        }

    var onboardDismissed: Boolean
        get() = sp.getBoolean("onboard_dismissed", false)
        set(v) {
            sp.edit().putBoolean("onboard_dismissed", v).apply()
        }

    var statsRaw: String
        get() = sp.getString("stats", "") ?: ""
        set(v) {
            sp.edit().putString("stats", v).apply()
        }

    var outboxRaw: String
        get() = sp.getString("outbox", "") ?: ""
        set(v) {
            sp.edit().putString("outbox", v).apply()
        }

    var digestRaw: String
        get() = sp.getString("digest_q", "") ?: ""
        set(v) {
            sp.edit().putString("digest_q", v).apply()
        }

    var recentRaw: String
        get() = sp.getString("recent", "") ?: ""
        set(v) {
            sp.edit().putString("recent", v).apply()
        }

    private fun longMap(key: String): LinkedHashMap<String, Long> {
        val out = LinkedHashMap<String, Long>()
        try {
            val o = JSONObject(sp.getString(key, "{}") ?: "{}")
            val it = o.keys()
            while (it.hasNext()) {
                val k = it.next()
                out[k] = o.optLong(k, 0L)
            }
        } catch (e: Exception) {
            // ignore a corrupted value
        }
        return out
    }

    private fun saveLongMap(key: String, m: Map<String, Long>) {
        val o = JSONObject()
        for ((k, v) in m) o.put(k, v)
        sp.edit().putString(key, o.toString()).apply()
    }

    /** Muted accounts: user -> mute ends at (millis) */
    @Synchronized
    fun mutedUntil(user: String): Long = longMap("muted")[user] ?: 0L

    @Synchronized
    fun setMute(user: String, until: Long) {
        val m = longMap("muted")
        if (until <= 0L) m.remove(user) else m[user] = until
        saveLongMap("muted", m)
    }

    @Synchronized
    fun checkedAt(user: String): Long = longMap("checked")[user] ?: 0L

    @Synchronized
    fun setChecked(user: String, at: Long) {
        val m = longMap("checked")
        m[user] = at
        saveLongMap("checked", m)
    }

    var dynamicColors: Boolean
        get() = sp.getBoolean("dynamic_colors", false)
        set(v) {
            sp.edit().putBoolean("dynamic_colors", v).apply()
        }

    var lastRun: Long
        get() = sp.getLong("last_run", 0L)
        set(v) {
            sp.edit().putLong("last_run", v).apply()
        }

    /** "label=untilMillis;..." - sources to skip for a while; kept so a fresh process remembers it. */
    var badRaw: String
        get() = sp.getString("bad", "") ?: ""
        set(v) {
            sp.edit().putString("bad", v).apply()
        }

    var logRaw: String
        get() = sp.getString("log", "") ?: ""
        set(v) {
            sp.edit().putString("log", v).apply()
        }

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) {
            sp.edit().putBoolean("enabled", v).apply()
        }

    var nitterOverride: String
        get() = sp.getString("nitter", "") ?: ""
        set(v) {
            sp.edit().putString("nitter", v.trim()).apply()
        }

    var teapotOverride: String
        get() = sp.getString("teapot", "") ?: ""
        set(v) {
            val s = v.trim()
            sp.edit().putString("teapot", s).apply()
        }

    /** Last source that worked; tried first next time. Only written when it changes. */
    var best: String
        get() = sp.getString("best", "") ?: ""
        set(v) {
            if (v != best) sp.edit().putString("best", v).apply()
        }

    // ---- followed accounts: username -> last seen tweet id ("" = set the start point on the next check)

    @Synchronized
    fun accounts(): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        try {
            val o = JSONObject(sp.getString("accounts", "{}") ?: "{}")
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = o.optString(k, "")
            }
        } catch (e: Exception) {
            // ignore a corrupted value
        }
        return out
    }

    private fun saveAccounts(m: Map<String, String>) {
        val o = JSONObject()
        for ((k, v) in m) o.put(k, v)
        sp.edit().putString("accounts", o.toString()).apply()
    }

    @Synchronized
    fun addAccount(user: String) {
        val m = accounts()
        if (!m.containsKey(user)) {
            m[user] = ""
            saveAccounts(m)
        }
    }

    @Synchronized
    fun removeAccount(user: String) {
        val m = accounts()
        m.remove(user)
        saveAccounts(m)
        val c = cfgMap()
        if (c.remove(user) != null) saveCfgMap(c)
        setMute(user, 0L)
        // posts of this account that were waiting must not be sent later (with default settings = every target)
        Outbox.removeUser(user)
        Digest.removeUser(user)
    }

    // ---- per-account settings

    private fun cfgMap(): LinkedHashMap<String, AccountCfg> {
        val out = LinkedHashMap<String, AccountCfg>()
        try {
            val o = JSONObject(sp.getString("acfg", "{}") ?: "{}")
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = AccountCfg.fromJson(o.optJSONObject(k))
            }
        } catch (e: Exception) {
            // ignore a corrupted value
        }
        return out
    }

    private fun saveCfgMap(m: Map<String, AccountCfg>) {
        val o = JSONObject()
        for ((k, v) in m) o.put(k, v.toJson())
        sp.edit().putString("acfg", o.toString()).apply()
    }

    @Synchronized
    fun accountCfg(user: String): AccountCfg = cfgMap()[resolveAccount(user) ?: user] ?: AccountCfg()

    /** The followed account's stored name for this name (ignoring letter case), or null when it is not followed. */
    fun resolveAccount(name: String): String? {
        if (name.isEmpty()) return null
        val m = accounts()
        if (m.containsKey(name)) return name
        return m.keys.firstOrNull { it.equals(name, ignoreCase = true) }
    }

    @Synchronized
    fun setAccountCfg(user: String, cfg: AccountCfg) {
        val m = cfgMap()
        if (cfg == AccountCfg()) m.remove(user) else m[user] = cfg
        saveCfgMap(m)
    }

    /** Backup restore: replaces accounts, their settings and the Telegram targets. */
    @Synchronized
    fun restore(accounts: Map<String, String>, cfgs: Map<String, AccountCfg>, targets: List<Target>) {
        saveAccounts(accounts)
        saveCfgMap(cfgs.filter { it.value != AccountCfg() })
        saveTargets(targets)
    }

    @Synchronized
    fun setLast(user: String, id: String) {
        val m = accounts()
        if (m.containsKey(user)) {
            m[user] = id
            saveAccounts(m)
        }
    }

    // ---- Telegram targets

    @Synchronized
    fun targets(): List<Target> {
        val out = ArrayList<Target>()
        try {
            val a = JSONArray(sp.getString("targets", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Target(o.getString("chat"), o.optLong("thread", 0L)))
            }
        } catch (e: Exception) {
            // ignore a corrupted value
        }
        return out
    }

    private fun saveTargets(l: List<Target>) {
        val a = JSONArray()
        for (t in l) a.put(JSONObject().put("chat", t.chat).put("thread", t.thread))
        sp.edit().putString("targets", a.toString()).apply()
    }

    @Synchronized
    fun addTarget(t: Target) {
        val l = targets().toMutableList()
        if (!l.contains(t)) {
            l.add(t)
            saveTargets(l)
        }
    }

    @Synchronized
    fun removeTarget(t: Target) {
        val l = targets().toMutableList()
        l.remove(t)
        saveTargets(l)
    }
}
