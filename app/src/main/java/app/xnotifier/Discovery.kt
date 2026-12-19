package app.xnotifier

import kotlin.random.Random

/** Finds new Nitter instances from public lists, tests them, and keeps the ones that really work. */
object Discovery {
    private const val DAY_MS = 24 * 3600_000L
    private const val MAX_NEW_PER_RUN = 15
    private const val MAX_KEEP = 25

    private val skipHosts = listOf(
        "github.com", "githubusercontent.com", "gitlab.com", "codeberg.org", "twitter.com", "x.com", "t.co", "t.me",
        "telegram.org", "wikipedia.org", "archive.org", "w3.org", "mozilla.org", "google.com", "reddit.com",
        "youtube.com", "shields.io", "cloudflare.com", "gstatic.com", "wikimedia.org", "apache.org", "creativecommons.org",
    )

    /** Every web address (scheme + host only) found in a text, minus well-known non-instance sites. */
    fun extract(text: String): List<String> {
        val out = LinkedHashSet<String>()
        for (m in Regex("https?://[A-Za-z0-9][A-Za-z0-9.-]*\\.[A-Za-z]{2,}").findAll(text)) {
            val u = m.value.lowercase().trimEnd('.', '-')
            val host = u.substringAfter("://")
            if (skipHosts.any { host == it || host.endsWith(".$it") }) continue
            out.add(if (u.startsWith("http://")) "https://$host" else u)
            if (out.size >= 200) break
        }
        return out.toList()
    }

    fun due(now: Long = System.currentTimeMillis()): Boolean = Store.autoSources && now - Store.discAt >= DAY_MS

    private fun known(): Set<String> {
        val all = ArrayList<String>()
        all.addAll(Engine.defaultNitter)
        all.addAll(Engine.defaultTeapot)
        all.addAll(Store.nitterOverride.split(",", "\n", " "))
        all.addAll(Store.teapotOverride.split(",", "\n", " "))
        return all.map { it.trim().trimEnd('/').lowercase() }.filter { it.isNotEmpty() }.toSet()
    }

    /**
     * Downloads the lists, tests new instances and re-tests the ones found earlier. Returns a short summary.
     * Takes a while (every test is a network request), so it runs about once a day.
     */
    fun refresh(log: (String) -> Unit): String {
        val texts = ArrayList<String>()
        for (u in Store.discoverUrls.split("\n", " ", ",").map { it.trim() }.filter { it.startsWith("http") }) {
            try {
                texts.add(Http.get(u, 15_000))
            } catch (e: Exception) {
                log("Source list $u: " + shortErr(e))
            }
        }
        if (texts.isEmpty()) {
            Store.discAt = System.currentTimeMillis() - DAY_MS + 6 * 3600_000L // try again in 6 hours
            return "Could not download any list"
        }
        val skip = known()
        val oldFound = Store.discovered()
        val candidates = texts.flatMap { extract(it) }.distinct().filter { !skip.contains(it) && !oldFound.contains(it) }
        val fresh = candidates.shuffled(Random(System.nanoTime())).take(MAX_NEW_PER_RUN)

        val keep = ArrayList<String>()
        var dropped = 0
        for (inst in oldFound) {
            if (Engine.probeRss(inst)) keep.add(inst) else dropped++
        }
        var added = 0
        for (inst in fresh) {
            if (keep.size >= MAX_KEEP) break
            if (Engine.probeRss(inst)) {
                keep.add(inst)
                added++
                log("✅ new instance $inst")
            }
        }
        Store.discoveredRaw = keep.joinToString("\n")
        Store.discAt = System.currentTimeMillis()
        val msg = "Source list updated: ${candidates.size} candidates seen, tested ${fresh.size}, added $added, removed $dropped, ${keep.size} in use"
        log(msg)
        return msg
    }
}
