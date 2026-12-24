package app.xnotifier

import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import org.json.JSONObject

/** One button that tests the whole setup and says what to fix. Runs on a background thread. */
object SetupCheck {
    fun run(ctx: Context, log: (String) -> Unit) {
        // ---- bot token
        val token = Store.botToken
        var botId = 0L
        if (token.isEmpty()) {
            log("❌ No bot token saved. Telegram > paste the token from @BotFather.")
        } else {
            try {
                val me = Tg.api(token, "getMe").optJSONObject("result")
                botId = me?.optLong("id", 0L) ?: 0L
                log("✅ Bot token works: @" + (me?.optString("username", "?") ?: "?"))
            } catch (e: Exception) {
                log("❌ Telegram rejected the token or could not be reached: " + (e.message ?: "error"))
            }
        }

        // ---- targets
        val targets = Store.targets()
        if (targets.isEmpty()) {
            log("⚠️ No Telegram target yet. Posts will only show on this phone.")
        } else if (token.isNotEmpty() && botId != 0L) {
            for (t in targets) {
                val chatId: Any = t.chat.toLongOrNull() ?: t.chat
                try {
                    val chat = Tg.api(token, "getChat", JSONObject().put("chat_id", chatId)).optJSONObject("result")
                    val title = chat?.optString("title", "").orEmpty().ifEmpty { chat?.optString("username", "").orEmpty() }
                    val type = chat?.optString("type", "") ?: ""
                    var note = ""
                    if (type == "channel" || type == "supergroup" || type == "group") {
                        val member = Tg.api(
                            token, "getChatMember", JSONObject().put("chat_id", chatId).put("user_id", botId)
                        ).optJSONObject("result")
                        val status = member?.optString("status", "") ?: ""
                        note = when {
                            status == "administrator" || status == "creator" -> ", the bot is an admin"
                            type == "channel" -> ""
                            else -> ", the bot is a member"
                        }
                        if (type == "channel" && status != "administrator" && status != "creator") {
                            log("❌ ${t.chat}: the bot is not an admin of this channel. Make it an admin that can post.")
                            continue
                        }
                    }
                    log("✅ ${t.chat}: $title$note")
                } catch (e: Exception) {
                    log("❌ ${t.chat}: " + (e.message ?: "error") + " (add the bot there, or check the id)")
                }
            }
        }

        // ---- Telegram control
        if (Store.controlOn && token.isNotEmpty()) {
            try {
                val hook = Tg.api(token, "getWebhookInfo").optJSONObject("result")
                if (!hook?.optString("url", "").isNullOrEmpty()) {
                    log("⚠️ This bot has a webhook set, so Telegram control cannot read messages. Use another bot or remove the webhook.")
                } else if (Store.controlIdList().isEmpty()) {
                    log("⚠️ Control is on but no allowed Telegram id is set. Send /start to the bot and paste your id.")
                } else {
                    log("✅ Control from Telegram is ready for ${Store.controlIdList().size} id(s)")
                }
            } catch (e: Exception) {
                log("⚠️ Could not check control: " + (e.message ?: "error"))
            }
        }

        // ---- this phone
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Store.phoneNotify && !nm.areNotificationsEnabled()) {
            log("❌ Notifications are blocked for XNotify. Allow them in the phone settings.")
        } else {
            log("✅ Notifications are allowed")
        }
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
            log("✅ Background running is allowed")
        } else {
            log("⚠️ Battery optimisation is on for XNotify, so checks can come late. Press Allow background running on Home.")
        }

        // ---- accounts and state
        val accounts = Store.accounts()
        if (accounts.isEmpty()) log("⚠️ No accounts followed yet.") else log("✅ Following ${accounts.size} account(s)")
        if (Store.targets().size > 1) {
            val all = accounts.keys.filter { Store.accountCfg(it).targets.isEmpty() }
            if (all.isNotEmpty()) log("⚠️ These accounts send to EVERY Telegram target (no target chosen): " + all.joinToString { "@$it" } + ". Tap Edit and choose one if that is not what you want.")
            val lost = accounts.keys.filter { u ->
                val k = Store.accountCfg(u).targets
                k.isNotEmpty() && Store.targets().none { k.contains(it.key()) }
            }
            if (lost.isNotEmpty()) log("❌ The chosen target of " + lost.joinToString { "@$it" } + " no longer exists, so nothing is sent to Telegram for them.")
        }
        if (Store.paused) log("⚠️ Paused from Telegram. Send /resume.")
        if (Quiet.active()) log("ℹ️ Quiet hours are active right now, so no checks run.")
        if (!Scheduler.isActive()) log("⚠️ XNotify is stopped. Press Start on Home.")
        val q = Outbox.size()
        if (q > 0) log("⚠️ $q post(s) are waiting to be sent to Telegram.")

        // ---- can X be reached?
        val probe = accounts.keys.firstOrNull() ?: "NASA"
        try {
            val t = Engine.fetchFeed(probe)
            log("✅ X is reachable: got ${t.size} posts of @$probe (via ${Store.best})")
        } catch (e: Exception) {
            log("❌ No source could load @$probe: " + (e.message ?: "error") + ". Open Source health for details.")
        }
        log("Setup check finished.")
    }
}
