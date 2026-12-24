package app.xnotifier

import android.content.Context

object Checker {
    private const val ALERT_AFTER = 3 // failed checks in a row before the phone is alerted
    const val ID_FAIL = 2

    /**
     * One pass over all followed accounts: fetch, and send what is new. Returns the number of posts sent.
     * deadline: stop starting new work after this time (Android limits background jobs to ~10 minutes).
     * force: ignore quiet hours and /pause (used by the "check now" buttons).
     */
    fun runCycle(ctx: Context, deadline: Long, verbose: Boolean, force: Boolean = false, keepGoing: () -> Boolean): Int {
        if (!force) {
            if (Store.paused) {
                if (verbose) AppLog.add("Paused from Telegram - skipping this check")
                return 0
            }
            if (Quiet.active()) {
                if (verbose) AppLog.add("Quiet hours - skipping this check")
                return 0
            }
        }
        var sent = 0
        var failsInRow = 0
        var attempted = 0
        var okCount = 0
        val startedAt = System.currentTimeMillis()
        // posts that could not be delivered earlier, and the daily digest when it is time
        try {
            Outbox.flush(ctx)
            Digest.sendIfDue(ctx)
        } catch (e: Exception) {
            AppLog.add("Queue: " + e.message)
        }
        for ((user, last0) in Store.accounts()) {
            if (!keepGoing() || System.currentTimeMillis() > deadline) break
            if (!Store.accounts().containsKey(user)) continue // removed while this check was running
            var last = last0
            // muted accounts are skipped; when the mute ends they start fresh (no flood of old posts)
            val mu = Store.mutedUntil(user)
            if (mu > 0L) {
                if (mu > startedAt) continue
                Store.setMute(user, 0L)
                Store.setLast(user, "")
                last = ""
            }
            val cfg = Store.accountCfg(user)
            if (!force && cfg.everySec > 0 && startedAt - Store.checkedAt(user) < cfg.everySec * 1000L) continue
            attempted++
            try {
                val tweets = Engine.fetchFeed(user, deadline).map { it.copy(account = user) }
                failsInRow = 0
                okCount++
                Store.setChecked(user, System.currentTimeMillis())
                if (last.isEmpty()) {
                    // first successful check: remember the newest post, don't send old ones
                    Store.setLast(user, tweets[0].id)
                    AppLog.add("@$user ready - new posts from now on will be sent")
                } else {
                    val lastNum = last.toLongOrNull() ?: 0L
                    val fresh = tweets.filter { it.num > lastNum }.take(cfg.catchUp.coerceIn(1, 20)).reversed()
                    val batch = if (Store.mergeThreads) Threads.merge(fresh) else fresh
                    for (t in batch) {
                        // the account may have been removed while this check was running
                        if (!Store.accounts().containsKey(user)) break
                        if (Filters.allow(t, cfg)) {
                            if (Store.dedupOn && Dedup.isDuplicate(t)) {
                                AppLog.add("Skipped a duplicate of @${t.user}")
                            } else if (cfg.digest) {
                                Digest.add(t)
                            } else {
                                val r = Sender.deliver(ctx, t)
                                if (r.failed.isNotEmpty()) Outbox.add(r.tweet, r.failed)
                                sent++
                                Thread.sleep(400)
                            }
                        }
                        Store.setLast(user, t.id) // skipped posts count as seen too
                    }
                }
            } catch (e: InterruptedException) {
                break
            } catch (e: Exception) {
                AppLog.add("@$user: " + e.message)
                failsInRow++
                if (failsInRow >= 2) {
                    AppLog.add("Several accounts failed in a row - stopping this check, will retry next time")
                    break
                }
            }
            try {
                Thread.sleep(1500)
            } catch (e: InterruptedException) {
                break
            }
        }
        Store.lastRun = System.currentTimeMillis()
        if (sent > 0) {
            AppLog.add("Sent $sent new post(s)")
        } else if (verbose) {
            AppLog.add("Check finished, nothing new")
        }
        trackFailures(ctx, attempted, okCount)
        XWidget.update(ctx)
        // once a day: look for new working Nitter instances (needs time left in this run)
        if (Discovery.due() && System.currentTimeMillis() < deadline - 150_000L && keepGoing()) {
            try {
                Discovery.refresh { AppLog.add(it) }
            } catch (e: Exception) {
                AppLog.add("Source list update failed: " + e.message)
            }
        }
        return sent
    }

    /** Alerts the phone once when X could not be reached for several checks in a row, and again when it is back. */
    private fun trackFailures(ctx: Context, attempted: Int, ok: Int) {
        if (attempted == 0) return
        if (ok > 0) {
            if (Store.failAlerted && Store.failAlerts) {
                Phone.alert(ctx, ID_FAIL, "XNotify is working again", "Posts can be fetched again.")
            }
            Store.failStreak = 0
            Store.failAlerted = false
            return
        }
        val n = Store.failStreak + 1
        Store.failStreak = n
        if (n >= ALERT_AFTER && !Store.failAlerted) {
            Store.failAlerted = true
            if (Store.failAlerts) {
                Phone.alert(
                    ctx, ID_FAIL, "XNotify can't reach X",
                    "$n checks in a row failed. Open the app and run Tools > Test sources."
                )
            }
        }
    }
}
