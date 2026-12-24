package app.xnotifier

import android.Manifest
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.navigation.NavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    companion object {
        private var lastPage = 0
    }

    private lateinit var drawer: DrawerLayout
    private lateinit var nav: NavigationView
    private lateinit var toolbar: MaterialToolbar
    private lateinit var scroll: ScrollView
    private lateinit var headerStatusTv: TextView
    private lateinit var cur: LinearLayout
    private val pages = ArrayList<LinearLayout>()
    private var night = false
    private val pageTitles = listOf(
        "Home", "Telegram", "Activity log", "History", "Source health", "Statistics", "Tools", "Settings", "Advanced sources", "About"
    )
    private val pageIcons = listOf(
        R.drawable.ic_home, R.drawable.ic_send, R.drawable.ic_log, R.drawable.ic_history, R.drawable.ic_health,
        R.drawable.ic_stats, R.drawable.ic_tools, R.drawable.ic_settings, R.drawable.ic_source, R.drawable.ic_info
    )

    private val ui = Handler(Looper.getMainLooper())

    private lateinit var statusTv: TextView
    private lateinit var modeTv: TextView
    private lateinit var statusCard: MaterialCardView
    private lateinit var statIntervalTv: TextView
    private lateinit var statAccountsTv: TextView
    private lateinit var statLastTv: TextView
    private lateinit var statIntervalLb: TextView
    private lateinit var statAccountsLb: TextView
    private lateinit var statLastLb: TextView
    private lateinit var tokenBox: LinearLayout
    private var replacingToken = false
    private var tokenEt: TextInputEditText? = null
    private lateinit var startBtn: MaterialButton
    private lateinit var logTv: TextView
    private lateinit var accountsBox: LinearLayout
    private lateinit var historyBox: LinearLayout
    private lateinit var healthBox: LinearLayout
    private lateinit var statsBox: LinearLayout
    private lateinit var onboardCard: MaterialCardView
    private lateinit var onboardBox: LinearLayout
    private var onboardSig = ""
    private lateinit var setupTv: TextView
    private lateinit var discInfoTv: TextView
    private lateinit var digestBtn: MaterialButton
    private lateinit var digestTimeBtn: MaterialButton
    private lateinit var urgentEt: TextInputEditText
    private lateinit var langEt: TextInputEditText
    private lateinit var discEt: TextInputEditText
    private lateinit var quietStartBtn: MaterialButton
    private lateinit var quietEndBtn: MaterialButton
    private lateinit var controlEt: TextInputEditText
    private val reqExport = 101
    private val reqImport = 102
    private lateinit var targetsBox: LinearLayout
    private lateinit var intervalInfoTv: TextView
    private lateinit var presetGroup: ChipGroup
    private lateinit var unitGroup: ChipGroup
    private lateinit var unitMin: Chip
    private lateinit var unitHour: Chip
    private lateinit var customLayout: TextInputLayout

    private lateinit var userEt: TextInputEditText
    private lateinit var chatEt: TextInputEditText
    private lateinit var threadEt: TextInputEditText
    private lateinit var customEt: TextInputEditText
    private lateinit var fxEt: TextInputEditText
    private lateinit var nitterEt: TextInputEditText
    private lateinit var teapotEt: TextInputEditText

    private val presets = linkedMapOf(
        "1 min" to 60, "5 min" to 300, "15 min" to 900, "1 hour" to 3600,
        "3 hours" to 10800, "6 hours" to 21600, "12 hours" to 43200, "24 hours" to 86400
    )
    private val presetChips = ArrayList<Pair<Chip, Int>>()
    private val minSec = 60
    private val maxSec = 7 * 86400

    private val ticker = object : Runnable {
        override fun run() {
            logTv.text = AppLog.text().ifEmpty { "Nothing yet." }
            updateStatus()
            ui.postDelayed(this, 2000)
        }
    }

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).toInt()

    private fun muted(): Int =
        MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (Store.secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        build()
        handleShare(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
    }

    /** "Share" an x.com link (or a @name) to XNotify to follow that account. */
    private fun handleShare(i: Intent?) {
        if (i == null || i.action != Intent.ACTION_SEND) return
        val txt = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
        setIntent(Intent()) // handle once
        val link = Regex("https?://\\S+").find(txt)?.value ?: txt.trim()
        val u = parseUsername(link)
        if (u == null) {
            toast("No X account found in the shared text")
            return
        }
        if (Store.accounts().containsKey(u)) {
            toast("@$u is already followed")
        } else {
            Store.addAccount(u)
            baseline(u)
            toast("Now following @$u")
        }
        refreshLists()
        showPage(0)
    }

    /** Remember the newest post so only later posts are sent. */
    private fun baseline(u: String) {
        AppLog.add("Added @$u - checking it now...")
        Thread {
            try {
                val t = Engine.fetchFeed(u)
                if (Store.accounts()[u] == "") Store.setLast(u, t[0].id)
                AppLog.add("@$u ready (${t.size} posts seen) - new posts from now on will be sent")
            } catch (e: Exception) {
                AppLog.add("@$u could not be loaded right now: ${e.message}")
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        AppLog.load()
        refreshLists()
        refreshIntervalUi()
        ui.post(ticker)
    }

    override fun onPause() {
        saveFields()
        ui.removeCallbacks(ticker)
        super.onPause()
    }

    // ------------------------------------------------------------------ view helpers

    private fun lp(top: Int = 0): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        p.topMargin = dp(top)
        return p
    }

    private fun text(t: String, style: Int, color: Int? = null): TextView {
        val tv = TextView(this)
        tv.text = t
        tv.setTextAppearance(style)
        if (color != null) tv.setTextColor(color)
        return tv
    }

    private fun body(t: String): TextView =
        text(t, com.google.android.material.R.style.TextAppearance_Material3_BodyMedium, muted())

    private var lastCard: MaterialCardView? = null

    private fun card(title: String): LinearLayout {
        val c = MaterialCardView(this, null, com.google.android.material.R.attr.materialCardViewOutlinedStyle)
        lastCard = c
        if (night) c.setCardBackgroundColor(Color.BLACK)
        val inner = LinearLayout(this)
        inner.orientation = LinearLayout.VERTICAL
        inner.setPadding(dp(16), dp(16), dp(16), dp(16))
        c.addView(inner)
        inner.addView(text(title, com.google.android.material.R.style.TextAppearance_Material3_TitleMedium))
        cur.addView(c, lp(12))
        return inner
    }

    private fun LinearLayout.put(v: View, top: Int = 8) {
        addView(v, lp(top))
    }

    private fun field(hint: String, value: String = "", numeric: Boolean = false): Pair<TextInputLayout, TextInputEditText> {
        val layout = TextInputLayout(this)
        layout.hint = hint
        val et = TextInputEditText(layout.context)
        et.setText(value)
        et.inputType =
            if (numeric) InputType.TYPE_CLASS_NUMBER
            else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        layout.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return Pair(layout, et)
    }

    private fun filled(t: String, onClick: () -> Unit): MaterialButton {
        val b = MaterialButton(this)
        b.text = t
        b.isAllCaps = false
        b.setOnClickListener { onClick() }
        return b
    }

    private fun outlined(t: String, onClick: () -> Unit): MaterialButton {
        val b = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        b.text = t
        b.isAllCaps = false
        b.setOnClickListener { onClick() }
        return b
    }

    private fun toggle(t: String, checked: Boolean, onChange: (Boolean) -> Unit): MaterialSwitch {
        val s = MaterialSwitch(this)
        s.text = t
        s.isChecked = checked
        s.setOnCheckedChangeListener { _, b -> onChange(b) }
        return s
    }

    private fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    }

    // ------------------------------------------------------------------ screen

    private fun surfaceColor(): Int =
        if (night) Color.BLACK
        else MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.WHITE)

    private fun newPage(): LinearLayout {
        val p = LinearLayout(this)
        p.orientation = LinearLayout.VERTICAL
        p.visibility = View.GONE
        pages.add(p)
        cur = p
        return p
    }

    private fun showPage(i: Int) {
        lastPage = i
        for ((k, p) in pages.withIndex()) p.visibility = if (k == i) View.VISIBLE else View.GONE
        toolbar.title = pageTitles[i]
        nav.setCheckedItem(i)
        scroll.scrollTo(0, 0)
        if (i == 3) refreshHistory()
        if (i == 4) refreshHealth()
        if (i == 5) refreshStats()
    }

    private fun build() {
        val bg = surfaceColor()
        window.setBackgroundDrawable(ColorDrawable(bg))

        // ---- left sidebar
        nav = NavigationView(this)
        nav.setBackgroundColor(bg)
        val header = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        header.setPadding(dp(24), dp(48), dp(24), dp(16))
        header.addView(text("XNotify", com.google.android.material.R.style.TextAppearance_Material3_TitleLarge))
        headerStatusTv = body("")
        header.addView(headerStatusTv, lp(4))
        nav.addHeaderView(header)
        for (i in pageTitles.indices) nav.menu.add(0, i, i, pageTitles[i]).setIcon(pageIcons[i])
        nav.setNavigationItemSelectedListener { item ->
            showPage(item.itemId)
            drawer.closeDrawers()
            true
        }

        // ---- top bar + scrolling content
        toolbar = MaterialToolbar(this)
        toolbar.setNavigationIcon(R.drawable.ic_menu)
        toolbar.setNavigationOnClickListener { drawer.openDrawer(Gravity.START) }
        scroll = ScrollView(this)
        scroll.clipToPadding = false
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(16), dp(4), dp(16), dp(48))
        scroll.addView(content)
        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.setBackgroundColor(bg)
        column.addView(toolbar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)))
        column.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        drawer = DrawerLayout(this)
        drawer.addView(column, DrawerLayout.LayoutParams(DrawerLayout.LayoutParams.MATCH_PARENT, DrawerLayout.LayoutParams.MATCH_PARENT))
        drawer.addView(nav, DrawerLayout.LayoutParams(dp(300), DrawerLayout.LayoutParams.MATCH_PARENT, Gravity.START))
        setContentView(drawer)

        // ================= page 0: Home
        content.addView(newPage())
        val status = card("")
        statusCard = lastCard!!
        status.removeViewAt(0) // no title, the big status text is the heading
        statusTv = text("", com.google.android.material.R.style.TextAppearance_Material3_HeadlineMedium)
        statusTv.setTypeface(null, Typeface.BOLD)
        status.put(statusTv, 0)
        modeTv = text("", com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
        status.put(modeTv, 2)
        val stats = LinearLayout(this)
        stats.orientation = LinearLayout.HORIZONTAL
        fun stat(label: String): Pair<TextView, TextView> {
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            val v = text("-", com.google.android.material.R.style.TextAppearance_Material3_TitleMedium)
            v.setTypeface(null, Typeface.BOLD)
            val l = text(label, com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
            col.addView(v)
            col.addView(l)
            stats.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            return Pair(v, l)
        }
        val s1 = stat("Interval")
        statIntervalTv = s1.first
        statIntervalLb = s1.second
        val s2 = stat("Accounts")
        statAccountsTv = s2.first
        statAccountsLb = s2.second
        val s3 = stat("Last check")
        statLastTv = s3.first
        statLastLb = s3.second
        status.put(stats, 16)
        startBtn = filled("Start") { toggleService() }
        startBtn.cornerRadius = dp(30)
        startBtn.textSize = 17f
        startBtn.setTypeface(null, Typeface.BOLD)
        startBtn.setIconResource(R.drawable.ic_play)
        status.addView(startBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(60)).also { it.topMargin = dp(20) })
        val bat = outlined("Allow background running") { askBatteryExemption() }
        bat.cornerRadius = dp(24)
        status.put(bat, 10)

        val ob = card("Get started")
        onboardCard = lastCard!!
        onboardBox = ob
        val iv = card("Check interval")
        iv.put(body("How often to look for new posts."), 4)
        presetGroup = ChipGroup(this)
        presetGroup.isSingleSelection = true
        presetGroup.isSelectionRequired = false
        for ((name, sec) in presets) {
            val chip = Chip(this)
            chip.text = name
            chip.isCheckable = true
            chip.setOnClickListener { applyInterval(sec) }
            presetGroup.addView(chip)
            presetChips.add(Pair(chip, sec))
        }
        iv.put(presetGroup, 8)
        iv.put(text("Custom interval", com.google.android.material.R.style.TextAppearance_Material3_LabelLarge), 12)
        val (cl, ce) = field("Amount", "", true)
        customLayout = cl
        customEt = ce
        iv.put(cl, 8)
        unitGroup = ChipGroup(this)
        unitGroup.isSingleSelection = true
        unitGroup.isSelectionRequired = true
        unitMin = Chip(this)
        unitMin.text = "Minutes"
        unitMin.isCheckable = true
        unitMin.isChecked = true
        unitHour = Chip(this)
        unitHour.text = "Hours"
        unitHour.isCheckable = true
        unitGroup.addView(unitMin)
        unitGroup.addView(unitHour)
        iv.put(unitGroup, 4)
        iv.put(filled("Set custom interval") { applyCustom() }, 8)
        intervalInfoTv = body("")
        iv.put(intervalInfoTv, 12)

        val acc = card("Accounts to follow")
        val (ul, ue) = field("Username or x.com link")
        userEt = ue
        acc.put(ul, 8)
        acc.put(filled("Add account") { addAccount() }, 8)
        acc.put(outlined("Import a list of accounts") {
            Dialogs.importAccounts(this) {
                toast(it)
                refreshLists()
            }
        }, 8)
        acc.put(outlined("Edit a whole group") { pickGroup() }, 8)
        accountsBox = LinearLayout(this)
        accountsBox.orientation = LinearLayout.VERTICAL
        acc.put(accountsBox, 8)

        // ================= page 1: Telegram
        content.addView(newPage())
        val tg = card("Telegram")
        tg.put(toggle("Send posts to Telegram", Store.sendTelegram) { Store.sendTelegram = it }, 4)
        tokenBox = LinearLayout(this)
        tokenBox.orientation = LinearLayout.VERTICAL
        tg.put(tokenBox, 8)
        refreshTokenUi()
        val (cl2, ce2) = field("Chat: @channelname or numeric id (-100...)")
        chatEt = ce2
        tg.put(cl2, 8)
        val (hl, he) = field("Topic id (optional, for topic groups)", "", true)
        threadEt = he
        tg.put(hl, 8)
        tg.put(filled("Add Telegram target") { addTarget() }, 8)
        targetsBox = LinearLayout(this)
        targetsBox.orientation = LinearLayout.VERTICAL
        tg.put(targetsBox, 8)
        tg.put(outlined("Send test message to targets") { testTargets() }, 8)
        tg.put(toggle("Instant view preview (fxtwitter card)", Store.fxPreview) { Store.fxPreview = it }, 12)
        val (fl, fe) = field("Preview domain", Store.fxDomain)
        fxEt = fe
        tg.put(fl, 8)

        val ct = card("Control from Telegram")
        ct.put(body("Send commands such as /add, /list or /interval 3h to your bot. Only the Telegram ids below are obeyed."), 4)
        ct.put(
            toggle("Enable control", Store.controlOn) {
                Store.controlOn = it
                Store.ctrlOffset = 0L // ignore commands sent while it was off
                restartIfActive()
            }, 8
        )
        val (il, ie) = field("Allowed Telegram user ids (comma separated)", Store.controlIds)
        controlEt = ie
        ct.put(il, 8)
        ct.put(
            body(
                "Send /start to your bot and it replies with your id. Use a bot that nothing else is reading " +
                    "(for example not your old GitHub bot at the same time), or Telegram reports a conflict."
            ), 8
        )
        ct.put(
            toggle("Instant replies (keeps a service running)", Store.controlLive) {
                Store.controlLive = it
                restartIfActive()
            }, 12
        )
        ct.put(body("Off: commands are answered at each check. On: within seconds, but uses more battery."), 2)

        val ms = card("Messages")
        ms.put(body("How posts look in Telegram."), 4)
        val tpl = ChipGroup(this)
        tpl.isSingleSelection = true
        tpl.isSelectionRequired = true
        for ((i, n) in listOf("Full", "Compact", "Minimal").withIndex()) {
            val chip = Chip(this)
            chip.text = n
            chip.isCheckable = true
            chip.isChecked = (Store.template == i)
            chip.setOnClickListener { Store.template = i }
            tpl.addView(chip)
        }
        ms.put(tpl, 8)
        ms.put(body("Full: name, text, quote, link. Compact: one line plus link. Minimal: only the text."), 4)
        ms.put(toggle("Merge a thread (own replies) into one message", Store.mergeThreads) { Store.mergeThreads = it }, 12)
        ms.put(toggle("Skip the same text posted by two accounts", Store.dedupOn) { Store.dedupOn = it }, 8)
        ms.put(toggle("Translate posts (text goes to Google Translate)", Store.translateOn) { Store.translateOn = it }, 8)
        val (ll, le) = field("Translate into (language code, e.g. en, hi, bn)", Store.translateLang)
        langEt = le
        ms.put(ll, 8)
        val (ul2, ue2) = field("Urgent words (comma separated): alarm sound + 🚨", Store.urgentWords)
        urgentEt = ue2
        ms.put(ul2, 12)
        ms.put(
            toggle("Buttons under posts: Mute 24h, Unfollow (needs Control)", Store.postButtons) {
                Store.postButtons = it
                if (it && !Store.controlOn) toast("Turn on Enable control above so the buttons work")
            }, 12
        )

        // ================= page 2: Activity log
        content.addView(newPage())
        val log = card("Activity log")
        log.put(body("Newest first. Press and hold the text to select part of it."), 4)
        logTv = TextView(this)
        logTv.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
        logTv.typeface = Typeface.MONOSPACE
        logTv.setTextIsSelectable(true)
        log.put(logTv, 12)
        log.put(filled("Copy log") { copyLog() }, 12)
        log.put(outlined("Clear log") {
            AppLog.clear()
            logTv.text = "Nothing yet."
        }, 8)

        // ================= page 3: History
        content.addView(newPage())
        val hist = card("Sent posts")
        hist.put(body("The last ${History.MAX} posts that were sent. Resend sends one again to its Telegram targets and this phone."), 4)
        hist.put(outlined("Clear history") {
            History.clear()
            refreshHistory()
        }, 12)
        historyBox = LinearLayout(this)
        historyBox.orientation = LinearLayout.VERTICAL
        hist.put(historyBox, 8)

        // ================= page 4: Source health
        content.addView(newPage())
        val hl2 = card("Sources")
        hl2.put(body("When each source last worked or failed. A source that failed is skipped for 10 minutes. ⭐ = tried first."), 4)
        hl2.put(filled("Test all sources now") { testHealth() }, 12)
        hl2.put(outlined("Refresh") { refreshHealth() }, 8)
        hl2.put(toggle("Find new sources automatically (once a day)", Store.autoSources) { Store.autoSources = it }, 12)
        discInfoTv = body("")
        hl2.put(discInfoTv, 4)
        hl2.put(outlined("Update source list now") { updateSources() }, 8)
        healthBox = LinearLayout(this)
        healthBox.orientation = LinearLayout.VERTICAL
        hl2.put(healthBox, 8)

        // ================= page 5: Statistics
        content.addView(newPage())
        val st = card("Posts sent")
        statsBox = st
        // filled by refreshStats()

        // ================= page 6: Tools
        content.addView(newPage())
        val tools = card("Tools")
        tools.put(body("Uses the account you typed on the Home page, or the first one in your list."), 4)
        tools.put(outlined("Test sources for the typed / first account") { testSources() }, 12)
        tools.put(outlined("Send latest post now (to targets and phone)") { sendLatest() }, 8)
        tools.put(outlined("Check all accounts now") { checkNow() }, 8)
        tools.put(outlined("Retry posts waiting for Telegram now") { retryQueue() }, 8)
        digestBtn = outlined("Send the daily digest now") { sendDigestNow() }
        tools.put(digestBtn, 8)
        val sc = card("Setup check")
        sc.put(body("Tests the bot token, each target, notifications, battery setting and whether X can be reached."), 4)
        sc.put(filled("Run setup check") { runSetupCheck() }, 12)
        setupTv = body("")
        sc.put(setupTv, 12)

        // ================= page 7: Settings
        content.addView(newPage())
        val look = card("Appearance")
        look.put(body("Dark uses pure black, which saves battery on OLED screens."), 4)
        val themeGroup = ChipGroup(this)
        themeGroup.isSingleSelection = true
        themeGroup.isSelectionRequired = true
        val themeNames = listOf("System", "Light", "Dark (AMOLED)")
        for ((i, n) in themeNames.withIndex()) {
            val chip = Chip(this)
            chip.text = n
            chip.isCheckable = true
            chip.isChecked = (Store.themeMode == i)
            chip.setOnClickListener { applyTheme(i) }
            themeGroup.addView(chip)
        }
        look.put(themeGroup, 8)
        look.put(
            toggle("Material You colors (restart app)", Store.dynamicColors) {
                Store.dynamicColors = it
                toast("Close and reopen the app to apply colors")
            }, 12
        )
        val priv = card("Privacy")
        priv.put(
            toggle("Block screenshots and hide app in recent apps (restart app)", Store.secureScreen) {
                Store.secureScreen = it
                toast("Close and reopen the app to apply")
            }, 8
        )
        val qh = card("Quiet hours")
        qh.put(body("No checks during these hours. Anything posted meanwhile is sent afterwards (the newest 5 per account)."), 4)
        qh.put(toggle("Pause checking at night", Store.quietOn) { Store.quietOn = it }, 8)
        val qrow = LinearLayout(this)
        qrow.orientation = LinearLayout.HORIZONTAL
        quietStartBtn = outlined("") { pickQuiet(true) }
        quietEndBtn = outlined("") { pickQuiet(false) }
        qrow.addView(quietStartBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).also { it.rightMargin = dp(8) })
        qrow.addView(quietEndBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        qh.put(qrow, 8)
        updateQuietButtons()

        val ph = card("This phone")
        ph.put(toggle("Show notifications on this phone", Store.phoneNotify) { Store.phoneNotify = it }, 4)
        ph.put(toggle("Alert me when X can't be reached", Store.failAlerts) { Store.failAlerts = it }, 8)
        ph.put(toggle("Keep CPU awake (live mode only, more battery)", Store.keepAwake) { Store.keepAwake = it }, 8)

        val dg = card("Daily digest")
        dg.put(body("Accounts marked 'daily digest' (tap an account on Home) are collected and sent as one message at this time."), 4)
        dg.put(outlined("") { pickDigestTime() }.also { digestTimeBtn = it }, 8)
        updateDigestButton()

        val bk = card("Backup and restore")
        bk.put(body("Saves accounts, their settings, Telegram targets and preferences. The bot token is never included."), 4)
        bk.put(filled("Export to a file") { exportFile() }, 12)
        bk.put(outlined("Import from a file") { importFile() }, 8)
        bk.put(outlined("Copy backup as text") { copyBackup() }, 8)
        bk.put(outlined("Restore from copied text") { restoreClipboard() }, 8)

        // ================= page 8: Advanced sources
        content.addView(newPage())
        val adv = card("Source lists (optional)")
        adv.put(body("Nitter RSS instances, comma separated. Empty = built-in list."), 4)
        val (nl, ne) = field("https://nitter.example, https://...", Store.nitterOverride)
        nitterEt = ne
        adv.put(nl, 8)
        adv.put(body("Teapawt/Teapot sites (no RSS), comma separated. Empty = built-in list."), 12)
        val (pl, pe) = field("https://teapawt.org, ...", Store.teapotOverride)
        teapotEt = pe
        adv.put(pl, 8)

        adv.put(body("Pages that list Nitter instances (one per line). XNotify reads them daily and tests every address found."), 12)
        val (dl, de) = field("https://...", Store.discoverUrls)
        de.minLines = 3
        de.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        discEt = de
        adv.put(dl, 8)

        // ================= page 9: About
        content.addView(newPage())
        val about = card("How it works")
        about.put(body(
            "Every 15 minutes or longer: battery-saver mode. Android wakes the app for each check, it looks at " +
                "your accounts for a minute or so and stops again. No notification, survives a restart.\n\n" +
                "Under 15 minutes: live mode. A service stays on with a notification. Faster, more battery.\n\n" +
                "Tap an account on Home to choose its Telegram targets, filters and sound."
        ), 8)
        val tips = card("Tips")
        tips.put(body(
            "- Press Allow background running on the Home page so Android doesn't delay checks.\n" +
                "- On Xiaomi, Oppo, Vivo and similar phones, also turn on Autostart for this app.\n" +
                "- If an account doesn't load, open Tools and run Test sources, then check the Activity log.\n" +
                "- Free access to X is unreliable; sources can be blocked or rate-limited at any time."
        ), 8)

        showPage(lastPage.coerceIn(0, pages.size - 1))
    }

    private fun refreshTokenUi() {
        tokenBox.removeAllViews()
        tokenEt = null
        if (Store.botToken.isNotEmpty() && !replacingToken) {
            tokenBox.addView(
                text("🔒  Bot token saved and hidden", com.google.android.material.R.style.TextAppearance_Material3_BodyLarge),
                lp(0)
            )
            tokenBox.addView(body("It is never shown again, not in this screen and not in the log."), lp(4))
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            val replace = outlined("Replace") {
                replacingToken = true
                refreshTokenUi()
            }
            val remove = outlined("Remove") {
                Store.botToken = ""
                refreshTokenUi()
                toast("Token removed")
            }
            row.addView(replace, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).also { it.rightMargin = dp(8) })
            row.addView(remove, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            tokenBox.addView(row, lp(12))
        } else {
            val (tl, te) = field("Paste bot token from @BotFather")
            te.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            tl.endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
            tokenEt = te
            tokenBox.addView(tl, lp(0))
            tokenBox.addView(filled("Save token (then it is hidden)") {
                val v = te.text.toString().trim()
                if (v.isEmpty()) {
                    toast("Paste the token first")
                } else {
                    Store.botToken = v
                    replacingToken = false
                    refreshTokenUi()
                    toast("Token saved and hidden")
                }
            }, lp(8))
            if (replacingToken) {
                tokenBox.addView(outlined("Cancel") {
                    replacingToken = false
                    refreshTokenUi()
                }, lp(8))
            }
        }
    }

    private fun short(sec: Int): String = when {
        sec % 86400 == 0 -> "${sec / 86400} d"
        sec % 3600 == 0 -> "${sec / 3600} h"
        sec % 60 == 0 -> "${sec / 60} min"
        else -> "$sec s"
    }

    private fun applyTheme(i: Int) {
        Store.themeMode = i
        AppCompatDelegate.setDefaultNightMode(
            when (i) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO
                2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    private fun copyLog() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("XNotify log", AppLog.text()))
        toast("Log copied")
    }

    private fun checkNow() {
        saveFields()
        if (Store.accounts().isEmpty()) {
            toast("Add at least one account first")
            return
        }
        AppLog.add("Manual check started...")
        Thread {
            Checker.runCycle(applicationContext, System.currentTimeMillis() + 5 * 60_000L, true, true) { true }
        }.start()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawer.isDrawerOpen(Gravity.START)) {
            drawer.closeDrawers()
        } else if (lastPage != 0) {
            showPage(0)
        } else {
            super.onBackPressed()
        }
    }

    private fun saveFields() {
        if (!::fxEt.isInitialized) return
        Store.fxDomain = fxEt.text.toString().trim()
        Store.controlIds = controlEt.text.toString()
        Store.nitterOverride = nitterEt.text.toString()
        Store.teapotOverride = teapotEt.text.toString()
        Store.urgentWords = urgentEt.text.toString().trim()
        Store.translateLang = langEt.text.toString().trim().lowercase().ifEmpty { "en" }
        Store.discoverUrls = discEt.text.toString().trim().ifEmpty { Store.DEFAULT_DISCOVER_URLS }
    }

    // ------------------------------------------------------------------ interval

    private fun human(sec: Int): String = when {
        sec % 86400 == 0 -> if (sec / 86400 == 1) "1 day" else "${sec / 86400} days"
        sec % 3600 == 0 -> if (sec / 3600 == 1) "1 hour" else "${sec / 3600} hours"
        sec % 60 == 0 -> if (sec / 60 == 1) "1 minute" else "${sec / 60} minutes"
        else -> "$sec seconds"
    }

    private fun refreshIntervalUi() {
        val cur = Store.intervalSec
        for ((chip, sec) in presetChips) chip.isChecked = (sec == cur)
        intervalInfoTv.text =
            if (cur >= Scheduler.SAVER_MIN_SEC && Scheduler.isLive())
                "Every ${human(cur)}. The service stays on because Telegram instant replies are enabled."
            else if (Scheduler.isLive())
                "Every ${human(cur)}: live mode. Fast, but a notification stays on and the battery is used more. " +
                    "Choose 15 minutes or longer for battery-saver mode."
            else
                "Every ${human(cur)}: battery-saver mode. Android wakes the app for each check, so nothing runs in " +
                    "between. Checks can be a little late when the phone is idle, and it keeps working after a restart."
    }

    private fun applyInterval(sec: Int) {
        val s = sec.coerceIn(minSec, maxSec)
        Store.intervalSec = s
        refreshIntervalUi()
        if (Store.enabled) {
            Scheduler.start(this)
            toast("Now checking every ${human(s)}")
        }
        updateStatus()
    }

    private fun applyCustom() {
        val n = customEt.text.toString().trim().toLongOrNull()
        if (n == null || n <= 0) {
            customLayout.error = "Enter a number"
            return
        }
        customLayout.error = null
        val mult = if (unitHour.isChecked) 3600L else 60L
        val sec = n * mult
        if (sec < minSec || sec > maxSec) {
            customLayout.error = "Between 1 minute and 7 days"
            return
        }
        applyInterval(sec.toInt())
    }

    private fun updateStatus() {
        val on = Scheduler.isActive()
        val onColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimaryContainer, Color.BLACK)
        val normal = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        val soft = muted()
        statusTv.text = when {
            !on -> "○  Stopped"
            Store.paused -> "●  Paused"
            Scheduler.isLive() -> "●  Running"
            else -> "●  Active"
        }
        modeTv.text = when {
            !on -> "Press Start to begin checking"
            Store.paused -> "Paused from Telegram - send /resume"
            Scheduler.isLive() -> "Live mode - a notification stays on"
            else -> "Battery saver - wakes only to check"
        }
        statIntervalTv.text = short(Store.intervalSec)
        statAccountsTv.text = Store.accounts().size.toString()
        val last = Store.lastRun
        statLastTv.text =
            if (last == 0L) "-" else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(last))
        if (on) {
            statusCard.setCardBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimaryContainer, Color.DKGRAY))
            for (t in listOf(statusTv, modeTv, statIntervalTv, statAccountsTv, statLastTv, statIntervalLb, statAccountsLb, statLastLb)) t.setTextColor(onColor)
            startBtn.backgroundTintList = ColorStateList.valueOf(MaterialColors.getColor(this, com.google.android.material.R.attr.colorError, Color.RED))
            startBtn.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnError, Color.WHITE))
            startBtn.setIconResource(R.drawable.ic_stop)
        } else {
            statusCard.setCardBackgroundColor(surfaceColor())
            for (t in listOf(statusTv, statIntervalTv, statAccountsTv, statLastTv)) t.setTextColor(normal)
            for (t in listOf(modeTv, statIntervalLb, statAccountsLb, statLastLb)) t.setTextColor(soft)
            startBtn.backgroundTintList = ColorStateList.valueOf(MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.YELLOW))
            startBtn.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimary, Color.BLACK))
            startBtn.setIconResource(R.drawable.ic_play)
        }
        startBtn.text = if (on) "Stop" else "Start"
        headerStatusTv.text = statusTv.text.toString().replace("  ", " ")
    }

    // ------------------------------------------------------------------ lists

    private fun row(label: String, onRemove: () -> Unit): View {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        val tv = text(label, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
        r.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(
            outlined("Remove", onRemove),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        return r
    }

    private fun accountRow(user: String): View {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(text("@$user", com.google.android.material.R.style.TextAppearance_Material3_BodyLarge))
        val left = Store.mutedUntil(user) - System.currentTimeMillis()
        val noTarget = Store.accountCfg(user).targets.isEmpty() && Store.targets().size > 1
        val sub = (if (noTarget) "⚠️ no Telegram target chosen · " else "") + (if (left > 0) "🔇 muted for ${left / 60000L + 1} min · " else "") + Store.accountCfg(user).summary()
        col.addView(text(sub, com.google.android.material.R.style.TextAppearance_Material3_BodySmall, muted()))
        col.setOnClickListener { Dialogs.editAccount(this, user) { refreshLists() } }
        r.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        r.addView(outlined("Edit") { Dialogs.editAccount(this, user) { refreshLists() } }, LinearLayout.LayoutParams(wrap, wrap).also { it.rightMargin = dp(6) })
        r.addView(outlined("Remove") {
            Store.removeAccount(user)
            refreshLists()
        }, LinearLayout.LayoutParams(wrap, wrap))
        return r
    }

    private fun refreshLists() {
        accountsBox.removeAllViews()
        val accounts = Store.accounts()
        if (accounts.isEmpty()) accountsBox.addView(body("No accounts yet."))
        val byGroup = accounts.keys.groupBy { Store.accountCfg(it).group }
        val order = byGroup.keys.filter { it.isNotEmpty() }.sorted() + (if (byGroup.containsKey("")) listOf("") else emptyList())
        for (g in order) {
            if (byGroup.size > 1 || g.isNotEmpty()) {
                accountsBox.addView(
                    text(if (g.isEmpty()) "No group" else g, com.google.android.material.R.style.TextAppearance_Material3_LabelLarge),
                    lp(14)
                )
            }
            for (user in byGroup[g] ?: emptyList()) accountsBox.addView(accountRow(user), lp(8))
        }
        refreshOnboarding()
        targetsBox.removeAllViews()
        val targets = Store.targets()
        if (targets.isEmpty()) targetsBox.addView(body("No Telegram targets yet."))
        for (t in targets) {
            val label = if (t.thread != 0L) "${t.chat}  (topic ${t.thread})" else t.chat
            targetsBox.addView(row(label) {
                Store.removeTarget(t)
                refreshLists()
            }, lp(6))
        }
    }

    // ------------------------------------------------------------------ groups, onboarding, tools

    private fun pickGroup() {
        val groups = Store.accounts().keys.map { Store.accountCfg(it).group }.filter { it.isNotEmpty() }.distinct().sorted()
        if (groups.isEmpty()) {
            toast("No groups yet. Open an account (Edit) and type a group name.")
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Edit which group?")
            .setItems(groups.toTypedArray()) { _, i ->
                val g = groups[i]
                val members = Store.accounts().keys.filter { Store.accountCfg(it).group == g }
                Dialogs.editAccount(this, g, members.ifEmpty { null }) { refreshLists() }
            }
            .show()
    }

    private fun refreshOnboarding() {
        val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        val steps = listOf(
            Triple("Paste your bot token (Telegram page)", Store.botToken.isNotEmpty() || !Store.sendTelegram, 1),
            Triple("Add a Telegram channel or group", Store.targets().isNotEmpty() || !Store.sendTelegram, 1),
            Triple("Follow an account", Store.accounts().isNotEmpty(), 0),
            Triple("Allow background running", pm.isIgnoringBatteryOptimizations(packageName), 0),
            Triple("Press Start", Scheduler.isActive(), 0),
        )
        val allDone = steps.all { it.second }
        onboardCard.visibility = if (Store.onboardDismissed || allDone) View.GONE else View.VISIBLE
        val sig = steps.joinToString("") { if (it.second) "1" else "0" }
        if (sig == onboardSig) return
        onboardSig = sig
        onboardBox.removeAllViews()
        onboardBox.addView(text("Get started", com.google.android.material.R.style.TextAppearance_Material3_TitleMedium))
        for ((t, done, _) in steps) {
            onboardBox.addView(
                text((if (done) "✅  " else "⬜  ") + t, com.google.android.material.R.style.TextAppearance_Material3_BodyMedium, if (done) muted() else null),
                lp(6)
            )
        }
        onboardBox.addView(outlined("Hide this") {
            Store.onboardDismissed = true
            onboardCard.visibility = View.GONE
        }, lp(12))
    }

    private fun refreshStats() {
        statsBox.removeAllViews()
        statsBox.addView(text("Posts sent", com.google.android.material.R.style.TextAppearance_Material3_TitleMedium))
        val days = Stats.perDay(14)
        val max = (days.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
        statsBox.addView(body("Last 14 days"), lp(4))
        val fmtIn = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val fmtOut = SimpleDateFormat("EEE d", Locale.getDefault())
        for ((d, n) in days.reversed()) {
            val label = try { fmtOut.format(fmtIn.parse(d)!!) } catch (e: Exception) { d }
            val bar = "█".repeat((n * 20 / max).coerceAtLeast(if (n > 0) 1 else 0))
            statsBox.addView(text("${label.padEnd(8)} $bar $n", com.google.android.material.R.style.TextAppearance_Material3_BodySmall).also { it.typeface = Typeface.MONOSPACE }, lp(2))
        }
        statsBox.addView(text("Per account (all time)", com.google.android.material.R.style.TextAppearance_Material3_TitleSmall), lp(16))
        val tot = Stats.totals()
        if (tot.isEmpty()) statsBox.addView(body("Nothing yet."), lp(4))
        for ((u, n) in tot.take(30)) statsBox.addView(body("@$u: $n"), lp(2))
        statsBox.addView(text("Source success rate", com.google.android.material.R.style.TextAppearance_Material3_TitleSmall), lp(16))
        val rates = Engine.successRates()
        if (rates.isEmpty()) statsBox.addView(body("No checks yet."), lp(4))
        for ((label, pct) in rates) statsBox.addView(body("$label: $pct%"), lp(2))
        statsBox.addView(outlined("Clear statistics") {
            Stats.clear()
            refreshStats()
        }, lp(16))
    }

    private fun runSetupCheck() {
        saveFields()
        setupTv.text = "Checking..."
        val lines = ArrayList<String>()
        Thread {
            try {
                SetupCheck.run(this) { l ->
                    lines.add(l)
                    val txt = lines.joinToString("\n\n")
                    ui.post { setupTv.text = txt }
                }
            } catch (e: Exception) {
                lines.add("Setup check stopped: " + (e.message ?: "error"))
                ui.post { setupTv.text = lines.joinToString("\n\n") }
            }
        }.start()
    }

    private fun retryQueue() {
        saveFields()
        val n = Outbox.size()
        if (n == 0) {
            toast("Nothing is waiting")
            return
        }
        toast("Retrying $n post(s)...")
        Thread {
            val sent = Outbox.flush(this)
            AppLog.add("Retry: $sent of $n queued posts sent")
        }.start()
    }

    private fun sendDigestNow() {
        saveFields()
        Thread {
            val n = Digest.send(this)
            ui.post { toast(if (n > 0) "Digest sent ($n posts)" else "The digest is empty") }
        }.start()
    }

    private fun updateSources() {
        saveFields()
        toast("Looking for new sources (about a minute)...")
        Thread {
            try {
                Discovery.refresh { AppLog.add(it) }
            } catch (e: Exception) {
                AppLog.add("Source list update failed: " + e.message)
            }
            ui.post { if (lastPage == 4) refreshHealth() }
        }.start()
    }

    private fun updateDigestButton() {
        digestTimeBtn.text = "Send at " + Quiet.fmt(Store.digestAt)
    }

    private fun pickDigestTime() {
        TimePickerDialog(this, { _, h, m ->
            Store.digestAt = h * 60 + m
            updateDigestButton()
        }, Store.digestAt / 60, Store.digestAt % 60, true).show()
    }

    // ------------------------------------------------------------------ actions

    private fun toggleService() {
        saveFields()
        if (Scheduler.isActive()) {
            Scheduler.stop(this)
        } else {
            if (Store.accounts().isEmpty()) {
                toast("Add at least one account first")
                return
            }
            Scheduler.start(this)
        }
        updateStatus()
    }

    private fun askBatteryExemption() {
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            toast("Open Settings > Apps > XNotify > Battery and choose Unrestricted")
        }
    }

    private fun addAccount() {
        val u = parseUsername(userEt.text.toString())
        if (u == null) {
            toast("Enter a valid X username or link")
            return
        }
        Store.addAccount(u)
        userEt.setText("")
        refreshLists()
        baseline(u)
    }

    private fun addTarget() {
        val chat = chatEt.text.toString().trim()
        if (chat.isEmpty()) {
            toast("Enter a channel/group id or @name")
            return
        }
        val thread = threadEt.text.toString().trim().toLongOrNull() ?: 0L
        Store.addTarget(Target(chat, thread))
        chatEt.setText("")
        threadEt.setText("")
        refreshLists()
    }

    private fun testTargets() {
        saveFields()
        val token = Store.botToken
        val targets = Store.targets()
        if (token.isEmpty() || targets.isEmpty()) {
            toast("Enter the bot token and add a target first")
            return
        }
        Thread {
            for (t in targets) {
                val err = Tg.sendText(token, t, "✅ XNotify is connected here.")
                AppLog.add(if (err == null) "✅ test message sent to ${t.chat}" else "❌ ${t.chat}: $err")
            }
        }.start()
    }

    private fun restartIfActive() {
        if (Store.enabled) Scheduler.start(this)
        refreshIntervalUi()
        updateStatus()
    }

    private fun updateQuietButtons() {
        quietStartBtn.text = "From " + Quiet.fmt(Store.quietStart)
        quietEndBtn.text = "To " + Quiet.fmt(Store.quietEnd)
    }

    private fun pickQuiet(start: Boolean) {
        val cur = if (start) Store.quietStart else Store.quietEnd
        TimePickerDialog(this, { _, h, m ->
            if (start) Store.quietStart = h * 60 + m else Store.quietEnd = h * 60 + m
            updateQuietButtons()
        }, cur / 60, cur % 60, true).show()
    }

    // ---- history

    private fun refreshHistory() {
        historyBox.removeAllViews()
        val items = History.list()
        if (items.isEmpty()) {
            historyBox.addView(body("Nothing sent yet."))
            return
        }
        val fmt = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())
        for ((t, ts) in items) {
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL
            box.addView(text("@${t.user}  ·  " + fmt.format(Date(ts)), com.google.android.material.R.style.TextAppearance_Material3_LabelLarge))
            val snippet = t.text.ifEmpty { "(media post)" }.let { if (it.length > 180) it.substring(0, 180) + "…" else it }
            box.addView(text(snippet, com.google.android.material.R.style.TextAppearance_Material3_BodyMedium), lp(2))
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
            row.addView(outlined("Resend") {
                toast("Sending...")
                Thread {
                    val ok = Sender.send(applicationContext, t, false)
                    AppLog.add(if (ok) "Resent a post of @${t.user}" else "Could not resend a post of @${t.user}")
                }.start()
            }, LinearLayout.LayoutParams(wrap, wrap).also { it.rightMargin = dp(8) })
            row.addView(outlined("Open on X") {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(t.link)))
                } catch (e: Exception) {
                    toast("No app can open the link")
                }
            }, LinearLayout.LayoutParams(wrap, wrap))
            box.addView(row, lp(6))
            historyBox.addView(box, lp(16))
        }
    }

    // ---- source health

    private fun refreshHealth() {
        healthBox.removeAllViews()
        discInfoTv.text = "Found by auto-update: ${Store.discovered().size}" +
            (if (Store.discAt > 0) ", last update " + SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(Store.discAt)) else ", not updated yet")
        val fmt = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())
        val best = Store.best
        for ((label, h, cooling) in Engine.healthList()) {
            val mark = when {
                h == null -> "•"
                h.okAt >= h.errAt && h.okAt > 0 -> "✅"
                else -> "❌"
            }
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL
            box.addView(
                text("$mark  $label" + (if (label == best) "  ⭐" else ""), com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
            )
            val d = ArrayList<String>()
            if (h == null) d.add("not tried yet")
            else {
                if (h.okAt > 0) d.add("worked " + fmt.format(Date(h.okAt)))
                if (h.errAt > 0) d.add(h.err + " " + fmt.format(Date(h.errAt)))
            }
            if (cooling > 0) d.add("skipped until " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(cooling)))
            box.addView(text(d.joinToString("  ·  "), com.google.android.material.R.style.TextAppearance_Material3_BodySmall, muted()))
            healthBox.addView(box, lp(10))
        }
    }

    private fun testHealth() {
        saveFields()
        val u = pickUser() ?: "NASA"
        toast("Testing all sources (about a minute)...")
        Thread {
            Engine.testAll(u) { AppLog.add(it) }
            AppLog.add("Source test finished")
            ui.post { if (lastPage == 4) refreshHealth() }
        }.start()
    }

    // ---- backup

    private fun exportFile() {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/json"
        i.putExtra(Intent.EXTRA_TITLE, "xnotify-backup.json")
        startActivityForResult(i, reqExport)
    }

    private fun importFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        startActivityForResult(i, reqImport)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        try {
            if (requestCode == reqExport) {
                contentResolver.openOutputStream(uri)?.use { it.write(Backup.export().toByteArray(Charsets.UTF_8)) }
                toast("Backup saved")
            } else if (requestCode == reqImport) {
                val txt = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                afterRestore(Backup.import(txt))
            }
        } catch (e: Exception) {
            toast("Backup failed: " + e.message)
        }
    }

    private fun copyBackup() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("XNotify backup", Backup.export()))
        toast("Backup copied. Paste it somewhere safe.")
    }

    private fun restoreClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val txt = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
        if (txt.isEmpty()) {
            toast("Nothing copied")
            return
        }
        afterRestore(Backup.import(txt))
    }

    private fun afterRestore(msg: String) {
        toast(msg)
        if (msg.startsWith("Restored")) {
            applyTheme(Store.themeMode)
            if (Store.enabled) Scheduler.start(this)
            recreate()
        }
    }

    private fun pickUser(): String? {
        val typed = parseUsername(userEt.text.toString())
        if (typed != null) return typed
        return Store.accounts().keys.firstOrNull()
    }

    private fun testSources() {
        val u = pickUser()
        if (u == null) {
            toast("Add or type an account first")
            return
        }
        saveFields()
        AppLog.add("Testing sources for @$u (this can take a minute)...")
        Thread {
            Engine.testAll(u) { AppLog.add(it) }
            AppLog.add("Source test finished")
        }.start()
    }

    private fun sendLatest() {
        val u = pickUser()
        if (u == null) {
            toast("Add or type an account first")
            return
        }
        saveFields()
        Thread {
            try {
                val t = Engine.fetchFeed(u)[0].copy(account = u)
                val ok = Sender.send(applicationContext, t)
                AppLog.add(if (ok) "Sent latest post of @$u" else "Could not deliver the latest post of @$u")
            } catch (e: Exception) {
                AppLog.add("@$u: ${e.message}")
            }
        }.start()
    }
}
