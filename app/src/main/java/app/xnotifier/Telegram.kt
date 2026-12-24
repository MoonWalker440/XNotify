package app.xnotifier

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Fmt {
    fun esc(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun fxLink(t: Tweet, domain: String): String {
        val sid = Regex("/status/(\\d+)").find(t.link)?.groupValues?.get(1) ?: t.id
        return "https://$domain/${t.user}/status/$sid"
    }

    private fun cut(s: String, n: Int): String = if (s.length > n) s.substring(0, n) + "…" else s

    /** Telegram HTML message. template: 0 full, 1 compact, 2 minimal (link and preview card only). */
    fun tweet(t: Tweet, fxPreview: Boolean, domain: String, template: Int = 0): String {
        val icon = when (t.kind) {
            "retweet" -> "🔁 "
            "reply" -> "↩️ "
            else -> ""
        }
        val alarm = if (t.urgent) "🚨 " else ""
        var links = "<a href=\"${t.link}\">View on X</a>"
        if (fxPreview) links += " · <a href=\"${fxLink(t, domain)}\">Instant view</a>"
        if (template == 2) {
            return alarm + esc(cut(t.text, 2200).ifEmpty { "(media post)" }) + "\n\n" + links
        }
        if (template == 1) {
            val one = cut(t.text.replace(Regex("\\s+"), " ").trim().ifEmpty { "(media post)" }, 240)
            var out = alarm + icon + "<b>" + esc(t.name) + "</b>: " + esc(one)
            if (t.translation.isNotEmpty()) out += "\n🌐 " + esc(cut(t.translation.replace(Regex("\\s+"), " "), 240))
            return out + "\n" + links
        }
        var head = alarm + icon + "<b>" + esc(t.name) + "</b> (@" + esc(t.user) + ")"
        if (t.replyTo.isNotEmpty()) head += "\n↩️ Replying to @" + esc(t.replyTo)
        var tail = ""
        if (t.quote.isNotEmpty()) tail += "\n\n<blockquote>" + esc(cut(t.quote, 500)) + "</blockquote>"
        if (t.translation.isNotEmpty()) {
            tail += "\n\n🌐 <i>Translated from " + esc(t.translatedFrom) + "</i>\n<blockquote>" +
                esc(cut(t.translation, 1000)) + "</blockquote>"
        }
        val body = esc(cut(t.text, 2200))
        return head + "\n\n" + body + tail + "\n\n" + links
    }
}

object Tg {
    /** Calls a Bot API method. Returns null on success or an error description. */
    private fun call(token: String, method: String, params: JSONObject): String? {
        val c = URL("https://api.telegram.org/bot$token/$method").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(params.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code in 200..299) return null
            val body = c.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            return try {
                JSONObject(body).optString("description", "HTTP $code")
            } catch (e: Exception) {
                "HTTP $code"
            }
        } catch (e: Exception) {
            return e.message ?: "network error"
        } finally {
            c.disconnect()
        }
    }

    /** Calls any Bot API method and returns the whole JSON answer. Throws IOException with Telegram's description. */
    fun api(token: String, method: String, params: JSONObject = JSONObject(), readMs: Int = 20_000): JSONObject {
        val c = URL("https://api.telegram.org/bot$token/$method").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 12_000
            c.readTimeout = readMs
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(params.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val d = try {
                    JSONObject(body).optString("description", "HTTP $code")
                } catch (e: Exception) {
                    "HTTP $code"
                }
                throw IOException(d)
            }
            return JSONObject(body)
        } finally {
            c.disconnect()
        }
    }

    /** Answers a tap on an inline button (best effort: Telegram only accepts answers for a short time). */
    fun answerCallback(token: String, id: String, text: String) {
        try {
            api(token, "answerCallbackQuery", JSONObject().put("callback_query_id", id).put("text", text))
        } catch (e: Exception) {
            // too late or already answered: the action itself was done anyway
        }
    }

    /** Long-poll for new bot messages. timeoutSec = 0 returns at once. Throws on errors. */
    fun updates(token: String, offset: Long, timeoutSec: Int): JSONArray {
        val c = URL("https://api.telegram.org/bot$token/getUpdates").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 15_000
            c.readTimeout = (timeoutSec + 15) * 1000
            c.setRequestProperty("Content-Type", "application/json")
            val p = JSONObject().put("offset", offset).put("timeout", timeoutSec)
            p.put("allowed_updates", JSONArray().put("message").put("callback_query"))
            c.outputStream.use { it.write(p.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code !in 200..299) {
                val body = c.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                val d = try {
                    JSONObject(body).optString("description", "HTTP $code")
                } catch (e: Exception) {
                    "HTTP $code"
                }
                throw IOException(d)
            }
            val body = c.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(body).optJSONArray("result") ?: JSONArray()
        } finally {
            c.disconnect()
        }
    }

    private fun base(target: Target, text: String): JSONObject {
        val p = JSONObject()
        val asNumber = target.chat.toLongOrNull()
        if (asNumber != null) p.put("chat_id", asNumber) else p.put("chat_id", target.chat)
        p.put("text", text)
        p.put("parse_mode", "HTML")
        if (target.thread != 0L) p.put("message_thread_id", target.thread)
        return p
    }

    fun sendText(token: String, target: Target, text: String): String? {
        val p = base(target, text)
        p.put("link_preview_options", JSONObject().put("is_disabled", true))
        return call(token, "sendMessage", p)
    }

    fun sendTweet(
        token: String, target: Target, t: Tweet, fxPreview: Boolean, domain: String,
        silent: Boolean = false, template: Int = 0, buttons: Boolean = false,
    ): String? {
        val p = base(target, Fmt.tweet(t, fxPreview, domain, template))
        if (silent) p.put("disable_notification", true)
        if (buttons) {
            val row = JSONArray()
            row.put(JSONObject().put("text", "🔇 Mute 24h").put("callback_data", "mu:24:" + t.user))
            row.put(JSONObject().put("text", "🚫 Unfollow").put("callback_data", "un:" + t.user))
            p.put("reply_markup", JSONObject().put("inline_keyboard", JSONArray().put(row)))
        }
        val lp = JSONObject()
        if (fxPreview) {
            // Telegram builds the rich preview card (images, video, quotes) from the fx link
            lp.put("url", Fmt.fxLink(t, domain)).put("prefer_large_media", true).put("show_above_text", false)
        } else {
            lp.put("is_disabled", true)
        }
        p.put("link_preview_options", lp)
        return call(token, "sendMessage", p)
    }
}

object Phone {
    fun channelFor(sound: Int): String = when (sound) {
        1 -> App.CH_SILENT
        2 -> App.CH_RING
        3 -> App.CH_ALARM
        else -> App.CH_ALERT
    }

    fun notify(ctx: Context, t: Tweet, sound: Int = 0) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val open = PendingIntent.getActivity(
            ctx,
            (t.num % 100_000L).toInt(),
            Intent(Intent.ACTION_VIEW, Uri.parse(t.link)),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        var body = t.text.ifEmpty { "(media post)" }
        if (t.quote.isNotEmpty()) body += "\n\n" + t.quote
        val n = Notification.Builder(ctx, channelFor(sound))
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(t.name + " (@" + t.user + ")")
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify((t.num % 1_000_000_000L).toInt(), n)
    }

    /** A status message (not a post), e.g. "X can't be reached". */
    fun alert(ctx: Context, id: Int, title: String, text: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(ctx, App.CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(id, n)
    }
}

object Sender {
    /**
     * The Telegram targets this account sends to: only the ones ticked in its settings.
     * Never "all targets" as a fallback: with several targets and none ticked (or the ticked ones deleted)
     * nothing goes to Telegram. Only when there is exactly one target does an account with no choice use it.
     */
    fun targetsFor(cfg: AccountCfg): List<Target> {
        val all = Store.targets()
        if (cfg.targets.isEmpty()) {
            if (all.size == 1) return all
            if (all.size > 1) AppLog.add("⚠️ An account has no Telegram target chosen - not sending to Telegram. Tap it on Home (Edit) and tick where its posts should go.")
            return emptyList()
        }
        val chosen = all.filter { cfg.targets.contains(it.key()) }
        if (chosen.isEmpty()) AppLog.add("⚠️ The Telegram target chosen for an account no longer exists - not sending to Telegram. Open the account (Edit) and choose a target.")
        return chosen
    }

    /** Failed targets can be tried again later. */
    class Result(val failed: List<Target>, val tweet: Tweet) {
        val ok: Boolean get() = failed.isEmpty()
    }

    /** Marks the post urgent and adds a translation when those options are on. */
    fun enrich(t: Tweet): Tweet {
        var x = t
        if (UrgentWords.matches(x)) x = x.copy(urgent = true)
        if (Store.translateOn && x.translation.isEmpty()) {
            val r = Translate.translate(x.text, Store.translateLang)
            if (r != null) x = x.copy(translatedFrom = r.first, translation = r.second)
        }
        return x
    }

    /**
     * Delivers one post, following the account's own settings.
     * only = send just to these targets (used when retrying); phone = also notify this phone;
     * record = add to history and statistics.
     */
    fun deliver(ctx: Context, t0: Tweet, only: List<Target>? = null, record: Boolean = true, phone: Boolean = true): Result {
        // Settings belong to the FOLLOWED account, not to the post's author (retweets and letter case differ).
        val acc = Store.resolveAccount(t0.account.ifEmpty { t0.user })
        val cfg = if (acc != null) Store.accountCfg(acc) else AccountCfg()
        val t = if (only == null) enrich(t0) else t0
        val sound = if (t.urgent) 3 else cfg.sound
        val failed = ArrayList<Target>()
        val token = Store.botToken
        if (Store.sendTelegram && token.isNotEmpty()) {
            val buttons = Store.postButtons && Control.ready()
            val list = if (only != null) only else if (acc != null) targetsFor(cfg) else {
                AppLog.add("Skipped Telegram for a post of @${t0.user}: that account is not followed (any more)")
                emptyList()
            }
            for (target in list) {
                val err = Tg.sendTweet(
                    token, target, t, Store.fxPreview, Store.fxDomain,
                    silent = sound == 1, template = Store.template, buttons = buttons
                )
                if (err != null) {
                    failed.add(target)
                    AppLog.add("Telegram ${target.chat}: $err")
                }
            }
        }
        if (phone && Store.phoneNotify) Phone.notify(ctx, t, sound)
        if (record) {
            History.add(t)
            Stats.record(acc ?: t.user)
        }
        return Result(failed, t)
    }

    /** True when the post reached every Telegram target (or there is nothing to send to). */
    fun send(ctx: Context, t: Tweet, record: Boolean = true): Boolean = deliver(ctx, t, null, record, true).ok
}
