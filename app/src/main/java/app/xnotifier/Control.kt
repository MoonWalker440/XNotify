package app.xnotifier

import android.content.Context
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Control XNotify by sending commands to your bot in Telegram. Only the user ids you list are obeyed. */
object Control {
    class Reply(val html: String?, val tweet: Tweet? = null, val after: (() -> Unit)? = null)

    @Volatile
    private var lastErr = ""

    fun ready(): Boolean = Store.controlOn && Store.botToken.isNotEmpty()

    /** Reads new messages and answers commands. timeoutSec = how long to wait for a message (0 = don't wait). */
    fun poll(ctx: Context, timeoutSec: Int) {
        val token = Store.botToken
        if (token.isEmpty()) return
        try {
            if (Store.ctrlOffset == 0L) {
                // first start: skip whatever is waiting so old commands are never run
                val old = Tg.updates(token, -1, 0)
                Store.ctrlOffset = if (old.length() > 0) old.getJSONObject(old.length() - 1).getLong("update_id") + 1 else 1L
                return
            }
            val updates = Tg.updates(token, Store.ctrlOffset, timeoutSec)
            lastErr = ""
            for (i in 0 until updates.length()) {
                val u = updates.getJSONObject(i)
                Store.ctrlOffset = u.getLong("update_id") + 1
                val cb = u.optJSONObject("callback_query")
                if (cb != null) {
                    val fromCb = cb.optJSONObject("from")?.optLong("id", 0L) ?: 0L
                    val answer = try {
                        callback(ctx, fromCb, cb.optString("data", ""))
                    } catch (e: Exception) {
                        "Failed: " + (e.message ?: "error")
                    }
                    Tg.answerCallback(token, cb.optString("id", ""), answer)
                    continue
                }
                val m = u.optJSONObject("message") ?: continue
                val text = m.optString("text", "")
                if (!text.startsWith("/")) continue
                val chat = m.getJSONObject("chat").getLong("id")
                val fromId = m.optJSONObject("from")?.optLong("id", 0L) ?: 0L
                val thread = if (m.optBoolean("is_topic_message", false)) m.optLong("message_thread_id", 0L) else 0L
                val target = Target(chat.toString(), thread)
                val r = try {
                    process(ctx, fromId, text)
                } catch (e: Exception) {
                    Reply("⚠️ " + Fmt.esc(e.message ?: "error"))
                } ?: continue
                if (r.html != null) Tg.sendText(token, target, r.html)
                if (r.tweet != null) Tg.sendTweet(token, target, r.tweet, Store.fxPreview, Store.fxDomain)
                r.after?.invoke()
            }
        } catch (e: IOException) {
            val msg = e.message ?: "network error"
            if (msg != lastErr) {
                lastErr = msg
                AppLog.add("Telegram control: $msg")
            }
            throw e
        }
    }

    /** A tap on a button under a post: "mu:<hours>:<user>" mutes, "un:<user>" unfollows. Returns the answer shown to the user. */
    fun callback(ctx: Context, fromId: Long, data: String): String {
        if (fromId == 0L || !Store.controlIdList().contains(fromId)) return "Not allowed"
        val p = data.split(":", limit = 3)
        return when (p[0]) {
            "mu" -> {
                val hours = p.getOrNull(1)?.toIntOrNull() ?: return "Bad button"
                val user = p.getOrNull(2)?.let { parseUsername(it) } ?: return "Bad button"
                if (!Store.accounts().containsKey(user)) return "@$user is not followed"
                Store.setMute(user, System.currentTimeMillis() + hours * 3600_000L)
                "Muted @$user for $hours h"
            }
            "un" -> {
                val user = p.getOrNull(1)?.let { parseUsername(it) } ?: return "Bad button"
                if (!Store.accounts().containsKey(user)) return "@$user is not followed"
                Store.removeAccount(user)
                "Unfollowed @$user"
            }
            else -> "Unknown button"
        }
    }

    private fun helpText(): String =
        "<b>XNotify commands</b>\n" +
            "/list - followed accounts\n" +
            "/add name [name...] - follow accounts (names or x.com links)\n" +
            "/remove name - unfollow\n" +
            "/latest [name] - show the newest post here\n" +
            "/now - check all accounts now\n" +
            "/status - what the app is doing\n" +
            "/interval 30m | 3h | 1d - change the check interval\n" +
            "/pause and /resume - stop or restart checking\n" +
            "/mute name [3h|1d] - mute one account (default 24 h); /unmute name\n" +
            "/digest - send the daily digest now\n" +
            "/quiet on|off - quiet hours\n" +
            "/targets - Telegram targets\n" +
            "/id - show your Telegram id"

    private fun time(ms: Long): String =
        if (ms == 0L) "never" else SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(ms))

    private fun human(sec: Int): String = when {
        sec % 86400 == 0 -> "${sec / 86400} d"
        sec % 3600 == 0 -> "${sec / 3600} h"
        sec % 60 == 0 -> "${sec / 60} min"
        else -> "$sec s"
    }

    /** Runs one command. Returns what to answer, or null to stay silent. Pure apart from Store and the network. */
    fun process(ctx: Context, fromId: Long, text: String): Reply? {
        val parts = text.trim().split(Regex("\\s+"))
        val cmd = parts[0].lowercase().substringBefore("@").removePrefix("/")
        val args = parts.drop(1)
        val allowed = fromId != 0L && Store.controlIdList().contains(fromId)
        if (!allowed) {
            return if (cmd == "start" || cmd == "id") {
                Reply(
                    "Your Telegram id is <code>$fromId</code>.\n" +
                        "To let this account control XNotify, add the id in the app: Telegram > Control from Telegram."
                )
            } else null
        }
        return when (cmd) {
            "start", "help" -> Reply(helpText())
            "id" -> Reply("Your Telegram id is <code>$fromId</code>.")
            "list" -> {
                val a = Store.accounts()
                if (a.isEmpty()) Reply("No accounts yet. Add one with /add name")
                else Reply(
                    "<b>Following ${a.size}</b>\n" +
                        a.keys.joinToString("\n") {
                            "@" + it + (if (Store.mutedUntil(it) > System.currentTimeMillis()) " 🔇" else "") +
                                "  <i>" + Fmt.esc(Store.accountCfg(it).summary()) + "</i>"
                        }
                )
            }
            "add" -> {
                val names = args.flatMap { it.split(",") }.filter { it.isNotBlank() }
                if (names.isEmpty()) return Reply("Usage: /add name [name...]")
                val added = ArrayList<String>()
                val bad = ArrayList<String>()
                for (n in names) {
                    val u = parseUsername(n)
                    if (u == null) bad.add(n) else {
                        Store.addAccount(u)
                        added.add("@$u")
                    }
                }
                var out = ""
                if (added.isNotEmpty()) out += "Added: " + added.joinToString(" ") + "\nTheir new posts will be sent from now on."
                if (bad.isNotEmpty()) out += (if (out.isEmpty()) "" else "\n") + "Not a username: " + Fmt.esc(bad.joinToString(" "))
                Reply(out)
            }
            "remove", "rm", "del" -> {
                val u = args.firstOrNull()?.let { parseUsername(it) } ?: return Reply("Usage: /remove name")
                if (Store.accounts().containsKey(u)) {
                    Store.removeAccount(u)
                    Reply("Removed @$u")
                } else Reply("@$u is not in the list")
            }
            "latest" -> {
                val u = args.firstOrNull()?.let { parseUsername(it) } ?: Store.accounts().keys.firstOrNull()
                    ?: return Reply("No accounts yet. Add one with /add name")
                val t = Engine.fetchFeed(u)[0]
                Reply(null, t)
            }
            "now", "check" -> {
                if (Store.accounts().isEmpty()) return Reply("No accounts yet. Add one with /add name")
                val n = Checker.runCycle(ctx, System.currentTimeMillis() + 4 * 60_000L, true, true) { true }
                Reply(if (n > 0) "Check done: sent $n new post(s)." else "Check done: nothing new.")
            }
            "status" -> {
                val state = when {
                    !Scheduler.isActive() -> "Stopped"
                    Scheduler.isLive() -> "Running (live mode)"
                    else -> "Active (battery saver)"
                }
                Reply(
                    "<b>$state</b>" + (if (Store.paused) " - paused" else "") + "\n" +
                        "Interval: ${human(Store.intervalSec)}\n" +
                        "Accounts: ${Store.accounts().size}\n" +
                        "Targets: ${Store.targets().size}\n" +
                        "Last check: ${time(Store.lastRun)}\n" +
                        "Waiting to be sent: ${Outbox.size()}, in the digest: ${Digest.list().size}\n" +
                        "Quiet hours: " + (if (Store.quietOn) "${Quiet.fmt(Store.quietStart)}-${Quiet.fmt(Store.quietEnd)}" else "off")
                )
            }
            "interval" -> {
                val sec = args.firstOrNull()?.let { parseInterval(it) }
                    ?: return Reply("Usage: /interval 30m, /interval 3h or /interval 1d (1 minute to 7 days)\nNow: ${human(Store.intervalSec)}")
                val wasLive = Scheduler.isLive()
                Store.intervalSec = sec
                val msg = "Interval set to ${human(sec)}" +
                    (if (Scheduler.isLive()) " (live mode)" else " (battery saver)")
                if (Store.enabled && (wasLive != Scheduler.isLive() || !Scheduler.isLive())) {
                    Reply(msg) { Scheduler.start(ctx) }
                } else Reply(msg)
            }
            "mute" -> {
                val u = args.firstOrNull()?.let { parseUsername(it) } ?: return Reply("Usage: /mute name [3h|1d]")
                if (!Store.accounts().containsKey(u)) return Reply("@$u is not in the list")
                val sec = args.getOrNull(1)?.let { parseInterval(it) } ?: 86400
                Store.setMute(u, System.currentTimeMillis() + sec * 1000L)
                Reply("Muted @$u for ${human(sec)}. It starts fresh afterwards.")
            }
            "unmute" -> {
                val u = args.firstOrNull()?.let { parseUsername(it) } ?: return Reply("Usage: /unmute name")
                if (Store.mutedUntil(u) == 0L) Reply("@$u is not muted")
                else {
                    Store.setMute(u, 1L) // ends at the next check, which starts the account fresh
                    Reply("Unmuted @$u")
                }
            }
            "digest" -> {
                val n = Digest.send(ctx)
                Reply(if (n > 0) "Digest sent ($n posts)." else "Nothing in the digest queue.")
            }
            "pause" -> {
                Store.paused = true
                Reply("Paused. Use /resume to continue.")
            }
            "resume" -> {
                Store.paused = false
                Reply("Resumed.")
            }
            "quiet" -> when (args.firstOrNull()?.lowercase()) {
                "on" -> {
                    Store.quietOn = true
                    Reply("Quiet hours on: ${Quiet.fmt(Store.quietStart)}-${Quiet.fmt(Store.quietEnd)}")
                }
                "off" -> {
                    Store.quietOn = false
                    Reply("Quiet hours off")
                }
                else -> Reply("Usage: /quiet on or /quiet off")
            }
            "targets" -> {
                val t = Store.targets()
                if (t.isEmpty()) Reply("No Telegram targets yet.")
                else Reply("<b>Targets</b>\n" + t.joinToString("\n") { Fmt.esc(it.chat) + if (it.thread != 0L) " (topic ${it.thread})" else "" })
            }
            else -> Reply("Unknown command. Send /help")
        }
    }
}
