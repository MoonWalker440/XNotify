package app.xnotifier

import android.text.InputType
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

object Dialogs {
    private fun dp(a: AppCompatActivity, n: Int): Int = (n * a.resources.displayMetrics.density).toInt()

    private fun label(a: AppCompatActivity, t: String, top: Int): TextView {
        val tv = TextView(a)
        tv.text = t
        tv.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(a, top)
        tv.layoutParams = lp
        return tv
    }

    private fun lp(a: AppCompatActivity, top: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        p.topMargin = dp(a, top)
        return p
    }

    private fun input(a: AppCompatActivity, hint: String, value: String, multiline: Boolean = false): Pair<TextInputLayout, TextInputEditText> {
        val l = TextInputLayout(a)
        l.hint = hint
        val e = TextInputEditText(l.context)
        e.setText(value)
        e.inputType =
            if (multiline) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        l.addView(e, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return Pair(l, e)
    }

    /** Where this account's posts go, which posts are skipped, and which sound they make. */
    fun editAccount(a: AppCompatActivity, user: String, members: List<String>? = null, onSaved: () -> Unit) {
        val cfg = Store.accountCfg(members?.firstOrNull() ?: user)
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(a, 24), dp(a, 8), dp(a, 24), dp(a, 8))

        col.addView(label(a, "Send to", 4))
        val targets = Store.targets()
        val boxes = ArrayList<Pair<MaterialCheckBox, Target>>()
        if (targets.isEmpty()) {
            col.addView(TextView(a).also { it.text = "No Telegram targets yet. Posts only go to this phone." }, lp(a, 4))
        } else {
            for (t in targets) {
                val cb = MaterialCheckBox(a)
                cb.text = if (t.thread != 0L) "${t.chat}  (topic ${t.thread})" else t.chat
                cb.isChecked = cfg.targets.contains(t.key())
                boxes.add(Pair(cb, t))
                col.addView(cb, lp(a, 0))
            }
            col.addView(TextView(a).also { it.text = "Tick where this account sends. With several targets, nothing ticked = nothing is sent to Telegram." }, lp(a, 0))
        }

        col.addView(label(a, "Which posts", 16))
        val sReplies = MaterialSwitch(a)
        sReplies.text = "Skip replies"
        sReplies.isChecked = cfg.noReplies
        col.addView(sReplies, lp(a, 4))
        val sRt = MaterialSwitch(a)
        sRt.text = "Skip retweets"
        sRt.isChecked = cfg.noRetweets
        col.addView(sRt, lp(a, 4))
        val sMedia = MaterialSwitch(a)
        sMedia.text = "Only posts with media"
        sMedia.isChecked = cfg.mediaOnly
        col.addView(sMedia, lp(a, 4))
        val inc = input(a, "Only if it contains (words, comma separated)", cfg.include)
        col.addView(inc.first, lp(a, 8))
        val exc = input(a, "Skip if it contains (words, comma separated)", cfg.exclude)
        col.addView(exc.first, lp(a, 8))

        col.addView(label(a, "How many missed posts to send", 16))
        var catchUp = cfg.catchUp
        val cuGroup = ChipGroup(a)
        cuGroup.isSingleSelection = true
        cuGroup.isSelectionRequired = true
        for (n in listOf(1, 3, 5, 10)) {
            val chip = Chip(a)
            chip.text = "Newest $n"
            chip.isCheckable = true
            chip.isChecked = (catchUp == n)
            chip.setOnClickListener { catchUp = n }
            cuGroup.addView(chip)
        }
        col.addView(cuGroup, lp(a, 4))
        col.addView(TextView(a).also { it.text = "After a long gap (phone off, quiet hours) only this many are sent." }, lp(a, 0))

        col.addView(label(a, "Check this account", 16))
        var every = cfg.everySec
        val evGroup = ChipGroup(a)
        evGroup.isSingleSelection = true
        evGroup.isSelectionRequired = false
        val evOpts = listOf("Every check" to 0, "1 h" to 3600, "3 h" to 10800, "6 h" to 21600, "12 h" to 43200, "24 h" to 86400)
        for ((n, v) in evOpts) {
            val chip = Chip(a)
            chip.text = n
            chip.isCheckable = true
            chip.isChecked = (every == v)
            chip.setOnClickListener { every = v }
            evGroup.addView(chip)
        }
        col.addView(evGroup, lp(a, 4))

        val sDigest = MaterialSwitch(a)
        sDigest.text = "Put in the daily digest (no single messages)"
        sDigest.isChecked = cfg.digest
        col.addView(sDigest, lp(a, 12))

        var groupName = cfg.group
        var groupEt: TextInputEditText? = null
        if (members == null) {
            val g = input(a, "Group (optional, e.g. News)", cfg.group)
            groupEt = g.second
            col.addView(g.first, lp(a, 12))
        }

        var muteHours = -1
        if (members == null) {
            val left = Store.mutedUntil(user) - System.currentTimeMillis()
            col.addView(
                label(a, if (left > 0) "Muted for another ${left / 60000L} min" else "Mute this account", 16)
            )
            val muGroup = ChipGroup(a)
            muGroup.isSingleSelection = true
            muGroup.isSelectionRequired = false
            for ((n, h) in listOf("Unmute" to 0, "1 h" to 1, "24 h" to 24, "7 days" to 168)) {
                val chip = Chip(a)
                chip.text = n
                chip.isCheckable = true
                chip.setOnClickListener { muteHours = h }
                muGroup.addView(chip)
            }
            col.addView(muGroup, lp(a, 4))
        }

        col.addView(label(a, "Phone notification sound", 16))
        var sound = cfg.sound
        val group = ChipGroup(a)
        group.isSingleSelection = true
        group.isSelectionRequired = true
        val names = listOf("Default", "Silent", "Ringtone", "Alarm")
        for ((i, n) in names.withIndex()) {
            val chip = Chip(a)
            chip.text = n
            chip.isCheckable = true
            chip.isChecked = (sound == i)
            chip.setOnClickListener { sound = i }
            group.addView(chip)
        }
        col.addView(group, lp(a, 4))
        col.addView(TextView(a).also { it.text = "Silent also makes the Telegram message arrive without a sound." }, lp(a, 0))

        val scroll = ScrollView(a)
        scroll.addView(col)
        MaterialAlertDialogBuilder(a)
            .setTitle(if (members == null) "@$user" else "Group $user (${members.size} accounts)")
            .setView(scroll)
            .setPositiveButton("Save") { _, _ ->
                if (groupEt != null) groupName = groupEt.text.toString().trim().replace(Regex("\\s+"), " ").take(24)
                val targetKeys = boxes.filter { it.first.isChecked }.map { it.second.key() }
                val inc2 = inc.second.text.toString().trim()
                val exc2 = exc.second.text.toString().trim()
                for (u in members ?: listOf(user)) {
                    val own = Store.accountCfg(u)
                    Store.setAccountCfg(
                        u,
                        AccountCfg(
                            targetKeys, sReplies.isChecked, sRt.isChecked, sMedia.isChecked, inc2, exc2, sound,
                            catchUp, every, if (members == null) groupName else own.group, sDigest.isChecked
                        )
                    )
                }
                if (members == null && muteHours >= 0) {
                    Store.setMute(user, if (muteHours == 0) 0L else System.currentTimeMillis() + muteHours * 3600_000L)
                    if (muteHours == 0) Store.setLast(user, "")
                }
                onSaved()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Paste many usernames or links at once. */
    fun importAccounts(a: AppCompatActivity, onDone: (String) -> Unit) {
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(a, 24), dp(a, 8), dp(a, 24), dp(a, 8))
        col.addView(TextView(a).also { it.text = "One per line, or separated by commas or spaces. @names and x.com links both work." })
        val f = input(a, "Usernames or links", "", true)
        f.second.minLines = 5
        col.addView(f.first, lp(a, 12))
        MaterialAlertDialogBuilder(a)
            .setTitle("Import accounts")
            .setView(col)
            .setPositiveButton("Import") { _, _ ->
                val seen = LinkedHashSet<String>()
                val bad = ArrayList<String>()
                for (tok in f.second.text.toString().split(Regex("[\\s,;]+")).filter { it.isNotBlank() }) {
                    val u = parseUsername(tok)
                    if (u == null) bad.add(tok) else seen.add(u)
                }
                val existing = Store.accounts().keys
                var added = 0
                for (u in seen) {
                    if (!existing.contains(u)) {
                        Store.addAccount(u)
                        added++
                    }
                }
                onDone(
                    "Added $added account(s)" +
                        (if (seen.size - added > 0) ", ${seen.size - added} already followed" else "") +
                        (if (bad.isNotEmpty()) ", ${bad.size} skipped (not a username)" else "")
                )
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
