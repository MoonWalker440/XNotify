<h1 align="center">🔔 XNotify</h1>

<p align="center"><b>⚡ Get new X (Twitter) posts on Telegram and on your phone, with no X account. ⚡</b></p>

---

## ✨ What is XNotify?

XNotify is an **Android app** that checks the public feeds of the accounts you follow and forwards every new post to
**📨 Telegram** (a channel, a group, or one topic of a topic group) and/or shows it as a **📱 notification on your phone**.

🏠 It runs **entirely on your own phone and internet**: **no server, no X login, no API key.**

🔗 Each Telegram post keeps the **View on X** link and adds an **Instant view** link, so Telegram shows the
fxtwitter preview card (images, video, quotes).

## 📸 Screenshot

<details>
 <summary>Expand</summary>

<br>

<p align="center">
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155515_055.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_954.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_740.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_583.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_572.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_564.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_516.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_507.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_455.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_379.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_358.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_345.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_203.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_188.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/XNotify/main/screenshot/IMG_20261219_155514_081.jpg" width="30%" />
</p>

</details>

---

## ⚙️ How it works

### 🔋 Battery-saver mode (15 minutes or longer)
Android wakes the app for each check. It looks at your accounts for **a minute or so and stops again**.
**No notification**, nothing runs in between, and it **survives a restart**.

### ⚡ Live mode (under 15 minutes)
A **service stays on** with a notification. **Faster, but uses more battery.**

### 👆 Per-account settings
**Tap an account on Home** to choose its Telegram targets, filters and sound.

### 💡 Tips
- ✅ Press **Allow background running** on the Home page so Android doesn't delay checks.
- 📵 On **Xiaomi, Oppo, Vivo** and similar phones, also turn on **Autostart** for this app.
- 🧪 If an account doesn't load, open **Tools**, run **Test sources**, then check the **Activity log**.
- ⚠️ Free access to X is unreliable; sources can be **blocked or rate-limited at any time**.

---

## 🌟 Features

### 🎨 Look and feel
- 🌗 **Material 3 design** with a left sidebar, light theme and a **true AMOLED black** dark theme (pure `#000000`).
  Optional **Material You** colors.
- 🧭 **Get started** checklist on Home, plus a **Statistics** page.

### ⏱️ Checking
- 🕒 **Check interval:** 1 min, 5 min, 15 min, 1 h, 3 h, 6 h, 12 h, 24 h, or **any custom value** from 1 minute to 7 days.
- 🎯 **Per-account frequency** (every check, 1 h ... 24 h) and **catch-up limit** (newest 1, 3, 5 or 10 after a gap).
- 🌙 **Quiet hours:** no checks at night (for example 23:00 to 07:00).
- 🚨 **Alerts when X can't be reached:** one notification after 3 failed checks in a row, another when it works again.

### 📨 Telegram
- 📣 Channels, groups and **topic (forum) groups**, several targets at once, test message button.
- 🎛️ **Message styles:** Full, Compact or Minimal.
- 🧵 **Thread merging:** a person's own reply chain becomes one message.
- ↩️ **Replies and quotes** shown as "Replying to @name" plus the quoted post.
- 🌍 **Translation** (optional; the post text is sent to Google Translate).
- 🔴 **Urgent words:** alarm sound on the phone and a 🚨 in Telegram.
- 🔘 **Buttons under posts:** Mute 24h and Unfollow (needs Control from Telegram on).
- 📰 **Daily digest:** accounts marked for it are sent as **one message** at a time you choose.
- 🔁 **Retry queue:** posts Telegram refused are kept up to 48 h and retried.
- 🧹 **Duplicate guard:** the same text from two accounts within 15 minutes is sent once.

### 👥 Accounts
- 🎚️ **Per-account settings:** targets, skip replies, skip retweets, media only, include and exclude words, sound
  (default, silent, ringtone, alarm).
- 🗂️ **Groups:** give accounts a group name and **edit a whole group at once**.
- 🔇 **Mute** one account for 1 h, 24 h or 7 days.
- 📥 **Import accounts:** paste a whole list of usernames or links.
- 📤 **Share to XNotify:** share an x.com link from any app to follow that account.

### 🛰️ Sources
- 🔄 **Several sources automatically:** Nitter RSS, Teapawt/Teapot pages and X's public embed timeline.
- 🏆 **Smarter choice:** sources are ranked by recent success rate.
- 🆕 **Auto-update:** once a day the app reads public Nitter lists, tests every address and keeps the working ones.
- 🩺 **Source health page** and a **Setup check** button that tests token, targets, notifications, battery and X.

### 🔐 Privacy and safety
- 🙈 **Hidden bot token:** once saved it is never shown again (only Replace or Remove) and is scrubbed from the log.
- 📵 Optional **Block screenshots**.
- 💾 **Backup and restore** to a file or as copied text. **The bot token is never included.**

### 📲 Handy extras
- 🧩 **Home screen widget** and **quick settings tile**: start or stop with one tap.
- 📜 **History** of the last 50 sent posts with **Resend**.
- 📈 **Statistics:** posts per day, per account, source success rates.
- 🎮 **Control from Telegram** (see below).

---

## 🛠️ Install (build the APK on GitHub, phone only)

1. 🆕 Create a new repository on github.com.
2. 📄 Add the workflow: *Add file > Create new file*, name it `.github/workflows/blank.yml` (the slashes create the
   folders), paste the contents of `blank.yml` from this zip, commit.
3. 📦 Upload the project: the whole **`XNotify.zip`**, or the unzipped files. The workflow handles both.
4. ▶️ Open the **Actions** tab. The build starts by itself (or press *Run workflow*) and takes **3 to 6 minutes**.
5. ⬇️ Open the finished run, scroll to **Artifacts**, download **`XNotify-apk`**, unzip it and install the APK
   (allow "install unknown apps" when asked).

> ❌ If the build fails, the real error is shown in the red **Build errors** box at the top of the run page.

> 🔑 Every build is signed with the same key (`app/keystore.jks`), so a new build installs **over** the old one. The
> key is in the repo on purpose: this is a personal sideloaded app, so do not reuse it for anything else.

---

## 🚀 Set up

1. 🤖 In Telegram, create a bot with **@BotFather** and copy its token.
2. 🔒 Open **Telegram** in the sidebar, paste the token and press **Save token**. It is hidden from then on.
3. 👮 Make the bot an **admin** of your channel (permission: post messages), or add it to your group.
4. 🎯 Add a target:
   - 📢 public channel: `@yourchannel`
   - 🔐 private channel or group: the numeric id, like `-1001234567890`
   - 🧵 topic group: also fill **Topic id**. Long-press a message in the topic > Copy link. A link like
     `https://t.me/c/1234567890/7/15` means chat id `-1001234567890` and topic id `7`.
5. 🧪 Press **Send test message to targets**. You should see ✅ in the Activity log.
6. ➕ On **Home**, add the accounts you want, pick an interval, press **Start**.
   Old posts are not sent, **only new ones from then on**.
7. 🎚️ Optional: tap an account to choose its own targets, filters and sound.
8. 🔋 Press **Allow background running** and choose *Allow*. On Xiaomi, Oppo, Vivo and similar phones, also turn on
   *Autostart* for the app in system settings.
9. 🩺 Not sure it all works? Open **Tools > Run setup check**.

---

## 🎮 Control from Telegram

1. ⚙️ Open **Telegram > Control from Telegram**, switch **Enable control** on.
2. 🆔 Send `/start` to your bot. It replies with your Telegram id. Type that id into **Allowed Telegram user ids**
   (several ids can be separated by commas). **Only these ids are obeyed**; everyone else is ignored.
3. ▶️ XNotify must be running (Start). In **battery-saver mode** commands are answered at each check. Turn on
   **Instant replies** to answer within seconds (keeps a service running, so more battery).
4. ⚠️ Use a bot that nothing else is reading, or Telegram reports a conflict.

| Command | What it does |
|---|---|
| `/list` | 📋 followed accounts and their settings |
| `/add name [name...]` | ➕ follow accounts (names or x.com links) |
| `/remove name` | ➖ unfollow |
| `/latest [name]` | 🆕 show the newest post here |
| `/now` | 🔍 check all accounts now |
| `/status` | 📊 what the app is doing |
| `/interval 30m`, `/interval 3h`, `/interval 1d` | ⏱️ change the check interval |
| `/pause` and `/resume` | ⏯️ stop or restart checking |
| `/mute name [3h]` and `/unmute name` | 🔇 mute or unmute one account |
| `/digest` | 📰 send the daily digest now |
| `/quiet on` or `/quiet off` | 🌙 quiet hours |
| `/targets` | 🎯 Telegram targets |
| `/id` | 🆔 your Telegram id |

---

## 🧩 Widget and quick tile

- 🖼️ **Widget:** long-press the home screen, choose Widgets, find XNotify. It shows the status and last check and has a
  Start/Stop button.
- 🔲 **Quick settings tile:** pull down the notification shade, edit the tiles, drag the XNotify tile in. Tap it to start or stop.

> If Android refuses to start live mode from the widget or tile, open the app and press **Start**.

---

## 📑 Sidebar pages

| Page | What it has |
|---|---|
| 🏠 **Home** | Status card with Start/Stop, interval chips, custom interval, accounts (Edit, Remove, Import, groups) |
| ✈️ **Telegram** | Hidden bot token, targets, test message, message styles, translation, control from Telegram |
| 📜 **Activity log** | What the app did, Copy and Clear |
| 🕘 **History** | The last 50 sent posts, Resend, Open on X |
| 🩺 **Source health** | Each source with when it last worked or failed, auto-update of the source list |
| 📈 **Statistics** | Posts per day (14 days), per account, source success rates |
| 🧰 **Tools** | Test sources, send latest post, check now, retry queue, send digest now, Setup check |
| ⚙️ **Settings** | Daily digest time, theme, Material You, privacy, quiet hours, notifications, failure alerts, backup |
| 🛰️ **Advanced sources** | Your own Nitter and Teapawt lists, instance list URLs (optional) |
| ℹ️ **About** | How the modes work, tips |

---

## 🩹 Troubleshooting

- 🔎 **An account won't load:** open *Tools > Test sources* and read the *Activity log*. ✅ or ❌ is shown per source;
  `HTTP 429` means rate-limited, "bad/blocked response" means the site returned a web page instead of the feed.
- 🐢 **Checks come late:** Android delays background work when the phone is idle. Allow background running and
  choose *Unrestricted* battery for the app.
- 🤐 **Telegram commands get no answer:** check the id is in the allowed list, control is enabled, the app is running,
  and read the Activity log for a "Telegram control" error (a conflict means another program reads the same bot).
- 🤔 **Nothing is sent after Start:** the first check only remembers the newest post of each account. New posts after
  that are sent.

---

## 📝 Notes

- ⚠️ Free, login-free access to X is unreliable. Many Nitter instances are dead or rate-limited, so some accounts may
  fail for a while.
- ⚖️ Automated access to X is against X's terms. XNotify uses no account, so there is nothing to ban, but a source
  can block your connection at any time.
- 📦 Package id: `app.xnotifier` (kept so updates install over earlier versions).

<p align="center"><b>Made with ❤️ for staying up to date, without the doomscrolling.</b></p>
