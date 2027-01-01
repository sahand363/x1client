package app.xo.ui

import app.xo.data.tl
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.xo.data.AutoSwitch
import app.xo.data.Cfg
import app.xo.data.Geo
import app.xo.data.Links
import app.xo.data.PingSort
import app.xo.data.Pinger
import app.xo.data.Ribbon
import app.xo.data.Store
import app.xo.data.WgTun
import app.xo.dns.Tests
import app.xo.win.Crash
import app.xo.win.DnsMode
import app.xo.win.Elevation
import app.xo.win.Paths
import app.xo.win.Prefs
import app.xo.win.WgWin
import app.xo.win.VpnRequest
import app.xo.win.XrayWin
import app.xo.xray.XrayConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * What the screens need: the Android app's Vm and MainActivity.VmImpl in one
 * class. Same rules: one connection at a time (DNS, VPN or WireGuard), the
 * DNS entry fails over through the ribbon, nothing selected = auto-pick.
 */
class Vm(val store: Store, private val scope: CoroutineScope) {
    var dnsBusy by mutableStateOf(false)
    var vpnBusy by mutableStateOf(false)
    /** 0 DNS, 1 VPN, 2 WireGuard. 0.1.2: X1 opens on the VPN tab. */
    var tab by mutableIntStateOf(1)
    var settingsOpen by mutableStateOf(false)

    /** 0.6.0: the sub tab in front (the DNS and VPN tabs share it), kept across restarts. */
    var subTab by mutableStateOf(Prefs.app.getString("sub_tab", ""))
    fun setSub(id: String) { subTab = id; saveSubTab(id) }
    /** The sub in front, or the first one. */
    fun currentRibbon(): Ribbon? = store.state.value.ribbons.let { l -> l.firstOrNull { it.id == subTab } ?: l.firstOrNull() }
    /** 0.6.0: a sub's dialog, opened by the tab's long press or the ⋮ menu: the ribbon's id and what. */
    var ribbonDlg by mutableStateOf<Pair<String, RibbonDlg>?>(null)
    /** 0.6.0: the + menu's choice, carried out by the screen (which holds the file pickers). */
    var importReq by mutableStateOf("")
    /** 0.6.0: the WireGuard tunnel the connect button turns on: the one up, else the last one tapped. */
    var wgPick by mutableStateOf("")

    /**
     * 0.6.0: v2rayNG's "import": sub links (http/https) become subs of their own;
     * config links go into the hand-made sub [into] (else the first hand-made one,
     * else a new one); a WireGuard file goes to the WireGuard tab.
     */
    fun importText(text: String, into: String = subTab): Boolean {
        val t = text.trim()
        if (t.isEmpty()) { toast(tl("چیزی برای وارد کردن نیست (کلیپ‌بورد خالی است)", "Nothing to import (clipboard is empty)")); return false }
        if (t.contains("[Interface]")) return addWg("", t)
        val lines = t.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val subs = lines.filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
        val rest = lines.filterNot { it in subs }
        var made = 0
        for (link in subs) {
            if (store.state.value.ribbons.any { it.sub.trim() == link }) continue
            val r = store.addRibbon(app.xo.data.Names.pick(store.names()), link)
            setSub(r.id); made++
            launch { refresh(r.id) }
        }
        if (rest.isEmpty()) {
            toast(when { made == 1 -> tl("ساب اضافه شد؛ در حال دریافت…", "Sub added; fetching…"); made > 1 -> tl("$made ساب اضافه شد", "$made subs added"); else -> tl("این ساب از قبل اضافه شده", "This sub is already added") })
            return made > 0
        }
        val all = store.state.value.ribbons
        val target = all.firstOrNull { it.id == into && it.sub.isBlank() } ?: all.firstOrNull { it.sub.isBlank() }
        val r = target ?: store.addRibbon(tl("دستی", "Manual"), "")
        val (n, w) = store.addManual(r.id, rest.joinToString("\n"))
        if (n == 0 && w == 0) {
            if (target == null) store.deleteRibbon(r.id)
            if (made == 0) toast(tl("لینکی شناخته نشد (vless، vmess، trojan، ss، hy2، tuic، wireguard یا لینک ساب)", "No link recognized (vless, vmess, trojan, ss, hy2, tuic, wireguard or a sub link)"))
            return made > 0
        }
        if (n > 0) setSub(r.id)
        toast(when {
            w == 0 -> tl("$n کانفیگ به «${r.name}» اضافه شد", "$n configs added to “${r.name}”")
            n == 0 -> tl("$w تونل وایرگارد به تب وایرگارد اضافه شد", "$w WireGuard tunnels added to the WireGuard tab")
            else -> tl("$n کانفیگ اضافه شد و $w تونل وایرگارد به تب وایرگارد رفت", "$n configs added and $w WireGuard tunnels moved to the WireGuard tab")
        } + if (made > 0) tl(" (و $made ساب)", " (and $made subs)") else "")
        return true
    }
    fun saveSubTab(id: String) = Prefs.app.putString("sub_tab", id)
    /** Settings: Iranian sites skip the VPN (Xray routing). */
    var iranDirect by mutableStateOf(Prefs.app.getBoolean("iran_direct", true))
    /** Settings: kill switch (X1's WFP filters hold while the VPN reconnects, switches or Xray dies). */
    var killSwitch by mutableStateOf(Prefs.app.getBoolean("kill_switch", true))
    /** Settings: QUIC (UDP 443) refused through the VPN so YouTube and browsers use TCP at once. */
    var blockQuic by mutableStateOf(Prefs.app.getBoolean("block_quic", true))
    /** Settings: order each ribbon's configs by ping (best first, no answer last). */
    var sortByPing by mutableStateOf(Prefs.app.getBoolean("sort_by_ping", true))
    /** 0.2.6: the 7-day usage chart on each sub (settings). */
    var usageChart by mutableStateOf(Prefs.app.getBoolean("usage_chart", true))
    /** 0.2.0 (Android 0.4.8) Settings: ping the connected ribbon every this many minutes and move to the fastest; 0 = off. */
    var autoPingMin by mutableIntStateOf(Prefs.app.getLong("auto_ping_min", 0).toInt())
    /** 0.2.0 Settings: the auto-ping may move to a config with another exit IP (off: same exit IP only). */
    var autoAnyIp by mutableStateOf(Prefs.app.getBoolean("auto_any_ip", false))
    /** 0.2.0: config id -> the exit IP it was seen to come out on (learned while connected). */
    val exitIps = HashMap<String, String>().also { m ->
        try {
            val j = org.json.JSONObject(Prefs.app.getString("exit_ips", "{}").ifBlank { "{}" })
            j.keys().forEach { k -> m[k] = j.getString(k) }
        } catch (_: Exception) {}
    }
    /** the diagnostics report is being gathered */
    var reportBusy by mutableStateOf(false)
    /** 0.2.1: a newer release found on GitHub (null: none, or not checked yet) */
    var updateRel by mutableStateOf<app.xo.data.Update.Rel?>(null)
    /** 0.2.1: download progress 0..100, or -1 when not downloading */
    var updatePct by mutableIntStateOf(-1)
    var updateBusy by mutableStateOf(false)
    /** 0.2.1: one line under the update card (up to date, an error, what is new) */
    var updateNote by mutableStateOf("")
    /** id -> ms; Pinger.FAIL for no answer, TESTING while it runs. */
    val pings = mutableStateMapOf<String, Int>()
    /** id -> tab whose ping is in [pings] (0 DNS, 1 VPN): the two tabs measure different things. */
    val pingTab = HashMap<String, Int>()
    private var snack: SnackbarHostState? = null
    val wg = WgWin

    init {
        // 0.1.2: Iranian sites learned from the tunnel's DNS answers (Android 0.4.4)
        XrayWin.learnSink = { answers, ctx ->
            if (store.state.value.learnIr) {
                val now = System.currentTimeMillis()
                val cur = store.state.value.learnedIr
                if (app.xo.xray.LearnedIr.observe(cur, answers, ctx, now) !== cur) store.editLearned { app.xo.xray.LearnedIr.observe(it, answers, ctx, now) }
            }
        }
    }

    /** false when the user said no to UAC: connecting will not work */
    val admin: Boolean = !Paths.isWindows || Elevation.isAdmin

    /** A failure inside a connect or ping shows its text instead of closing the app. */
    private val onError = CoroutineExceptionHandler { _, e ->
        dnsBusy = false; vpnBusy = false
        toast(tl("خطا: ${e.message ?: e.javaClass.simpleName}", "Error: ${e.message ?: e.javaClass.simpleName}"))
    }

    fun launch(block: suspend CoroutineScope.() -> Unit) { scope.launch(onError, block = block) }

    /** Runs a UI action; an exception becomes a message instead of a crash. */
    fun safe(block: () -> Unit) {
        try { block() } catch (e: Throwable) {
            dnsBusy = false; vpnBusy = false
            toast(tl("خطا: ${e.message ?: e.javaClass.simpleName}", "Error: ${e.message ?: e.javaClass.simpleName}"))
        }
    }

    fun bindSnack(s: SnackbarHostState) { snack = s }
    fun toast(msg: String) { val s = snack ?: return; launch { s.currentSnackbarData?.dismiss(); s.showSnackbar(msg) } }
    fun select(c: Cfg) = store.select(c.id)
    fun selectVpn(c: Cfg) = store.selectVpn(c.id)

    /**
     * A tap on a config in the DNS tab. While DNS is on, it moves to that
     * entry at once: the new entry is probed directly, then Windows is pointed
     * at it without putting the original DNS back in between.
     */
    fun pickDns(c: Cfg) {
        val was = store.state.value.selected
        store.select(c.id)
        val ds = DnsMode.status.value
        if (ds.on && c.id != was && !dnsBusy) startDns(Prefs.app.getBoolean("tcp", false))
    }

    /**
     * A tap on a config in the VPN tab. While the VPN is on, it switches to it
     * in place (Xray's outbound is swapped; the adapter, routes and kill
     * switch stay up): no moment with the real IP.
     */
    fun pickVpn(c: Cfg) {
        store.selectVpn(c.id)
        val xs = XrayWin.status.value
        if ((xs.on || xs.starting || xs.blocked) && c.id != xs.cfgId) {
            if (XrayConfig.problem(c.raw) != null) { toast(XrayConfig.problem(c.raw)!!); return }
            connectVpn(c.id)
            toast(tl("رفتن به «${c.name}» بدون قطع شدن", "Switch to “${c.name}” without disconnecting"))
        }
    }

    private fun needAdmin(): Boolean {
        if (admin) return false
        toast(tl("X1 بدون دسترسی Administrator باز شده؛ از بالای صفحه «اجرای دوباره با دسترسی ادمین» را بزنید", "X1 is running without Administrator access; tap “Run again as admin” at the top of the screen"))
        return true
    }

    suspend fun refresh(id: String) {
        try {
            val n = store.refresh(id)
            val how = if (store.lastOther) tl("ساب مستقیم (بیرون از تونل) به‌روز شد", "Sub updated directly (outside the tunnel)") else tl("ساب به‌روز شد", "Sub updated")
            toast(if (n > 0) tl("$how؛ $n تونل وایرگارد به تب وایرگارد اضافه شد", "$how; $n WireGuard tunnels added to the WireGuard tab") else how)
        } catch (e: Exception) {
            toast(e.message ?: tl("ساب دریافت نشد", "Couldn't fetch sub"))
        }
    }

    /**
     * v2rayN-style real delay of a config (ms), -1 when it fails, or
     * Int.MIN_VALUE when Xray cannot run this link. Blocking.
     */
    fun realDelay(c: Cfg): Int {
        val out = try { XrayConfig.outbound(c.raw) } catch (_: Exception) { return Int.MIN_VALUE }
        return XrayWin.realDelay(out)
    }

    /**
     * Pings a ribbon's configs, 3 at a time. [vpn] (the VPN tab): Xray's real
     * delay, the same number v2rayN shows; DNS tab: the server's own reply time.
     */
    fun pingRibbon(ribbonId: String, vpn: Boolean = false) {
        val r = store.state.value.ribbons.firstOrNull { it.id == ribbonId } ?: return
        if (r.configs.isEmpty()) { toast(tl("این ریبون کانفیگی ندارد", "This sub has no configs")); return }
        r.configs.forEach { pings[it.id] = TESTING; pingTab[it.id] = if (vpn) 1 else 0 }
        if (!vpn) {
            launch { Pinger.many(r.configs.map { Pinger.target(it) }, pingGate) { id, ms -> pings[id] = ms } }
            return
        }
        // each test starts a small xray.exe of its own: a few at a time
        r.configs.forEach { c -> launch { pings[c.id] = pingGate.withPermit { pingVpn(c) } } }
    }

    /**
     * 0.1.2 (Android 0.4.4): one gate for every ping in the app (ping-all, a
     * tapped chip, the mini bar, WireGuard): at most 3 tests run at once,
     * whatever started them.
     */
    val pingGate = Semaphore(3)

    /** Re-pings one config (a tap on its ping chip); ignored while it is already being tested. */
    fun pingOne(c: Cfg, vpn: Boolean) {
        if (pings[c.id] == TESTING) return
        pings[c.id] = TESTING; pingTab[c.id] = if (vpn) 1 else 0
        launch {
            val ms = try {
                pingGate.withPermit { if (vpn) pingVpn(c) else Pinger.one(Pinger.target(c)) }
            } catch (e: Throwable) { pings[c.id] = Pinger.FAIL; throw e }
            pings[c.id] = ms
        }
    }

    /**
     * 0.5.2: only the connected tunnel has a ping, and it is WireGuard's own:
     * the live line's number, measured through the tunnel. A tap measures it again.
     */
    fun pingTunnel(t: WgTun) { if (wg.status.value.upId == t.id) liveTick++ }

    /**
     * 0.5.3: the pings survive a restart (and, on Android, the screen being
     * rebuilt): [saved] is what [save] got last time; every change is saved again.
     */
    fun keepPings(saved: String?, save: (String) -> Unit) = launch {
        app.xo.data.PingCache.decode(saved).forEach { (id, v) ->
            if (id !in pings) { pings[id] = v.first; pingTab[id] = v.second }
        }
        androidx.compose.runtime.snapshotFlow { pings.toMap() }.collectLatest { p ->
            delay(1500)
            val ids = store.state.value.ribbons.flatMap { r -> r.configs.map { it.id } }.toSet()
            save(app.xo.data.PingCache.encode(p, HashMap(pingTab), ids))
        }
    }

    /** 0.5.3: sub ids whose usage was asked for lately (some servers send none). */
    private val usageAsked = HashMap<String, Long>()

    /** 0.5.3: keeps each sub's traffic and days left fresh: every 3 hours, quietly. */
    fun startUsage() = launch {
        while (true) {
            val now = System.currentTimeMillis()
            store.state.value.ribbons.filter { it.sub.isNotBlank() }.forEach { r ->
                val last = maxOf(r.usage.at, usageAsked[r.id] ?: 0)
                if (now - last < 3 * 3600_000L) return@forEach
                usageAsked[r.id] = now
                try { store.refreshUsage(r.id) } catch (e: CancellationException) { throw e } catch (_: Throwable) {}
            }
            delay(20 * 60_000L)
        }
    }

    /** Last order shown per ribbon and tab ("ribbonId|tab" -> config ids); kept while a test runs. */
    private val shownOrder = HashMap<String, List<String>>()

    /**
     * The order a ribbon's configs are shown in on a tab ([vpn] = the VPN tab).
     * Sort-by-ping off: the subscription's own order. Otherwise configs
     * measured on this tab first, best ping first; configs that gave no answer
     * ([Pinger.FAIL]) last; ones never measured on this tab keep their
     * subscription order in between (stable sort, [PingSort]).
     * While any config of the ribbon is being tested (ping-all or one tapped
     * chip) the order last shown is kept, so the list never jumps mid-test,
     * not even back to the subscription order; it re-sorts once the test ends.
     */
    fun displayConfigs(r: Ribbon, vpn: Boolean): List<Cfg> {
        if (!sortByPing) return r.configs
        val tab = if (vpn) 1 else 0
        val key = "${r.id}|$tab"
        fun ms(c: Cfg): Int? = if (pingTab[c.id] == tab) pings[c.id] else null
        if (r.configs.any { ms(it) == TESTING }) return PingSort.keep(r.configs, shownOrder[key])
        return PingSort.order(r.configs, ::ms).also { list -> shownOrder[key] = list.map { it.id } }
    }

    /**
     * Nothing selected on connect: the config of this tab with the lowest
     * measured ping, else the first one (VPN: the first Xray can run).
     */
    fun autoPick(vpn: Boolean): Cfg? {
        val all = store.state.value.ribbons.flatMap { it.configs }.filter { !vpn || XrayConfig.problem(it.raw) == null }
        val tab = if (vpn) 1 else 0
        return all.filter { pingTab[it.id] == tab && (pings[it.id] ?: -1) >= 0 }.minByOrNull { pings[it.id]!! } ?: all.firstOrNull()
    }

    /** The VPN tab's ping of one config (real delay; a link Xray cannot run gets the plain server ping). */
    suspend fun pingVpn(c: Cfg): Int {
        val ms = withContext(Dispatchers.IO) { realDelay(c) }
        // Real-delay measurement can fail for XHTTP/Hysteria2 even when the
        // config connects; fall back to the server-reply ping instead of
        // showing no ping for a working config.
        // 0.6.1: only for those two (and links Xray cannot run): a config of another kind whose real
        // delay failed does not work, and a server ping would dress it up as a good number.
        return if (ms == Int.MIN_VALUE || (ms == Pinger.FAIL && Pinger.realDelayShaky(c.raw))) Pinger.one(Pinger.target(c)) else ms
    }

    /** 0.2.0: saves the auto-ping interval (0 = off). */
    fun changeAutoPing(min: Int) {
        autoPingMin = min
        Prefs.app.putLong("auto_ping_min", min.toLong())
    }

    /** 0.2.0: saves whether the auto-ping may move to another exit IP. */
    fun changeAutoAnyIp(on: Boolean) {
        autoAnyIp = on
        Prefs.app.putBoolean("auto_any_ip", on)
    }

    /** 0.2.0: remembers (and saves) the exit IP [cfgId] came out on. */
    fun rememberExit(cfgId: String, ip: String) {
        if (cfgId.isEmpty() || ip.isEmpty() || exitIps[cfgId] == ip) return
        exitIps[cfgId] = ip
        // only configs that still exist are kept
        val ids = store.state.value.ribbons.flatMap { r -> r.configs.map { it.id } }.toSet()
        exitIps.keys.retainAll(ids)
        Prefs.app.putString("exit_ips", org.json.JSONObject(exitIps as Map<*, *>).toString())
    }

    /**
     * 0.2.0 (Android 0.4.8): pings every config of [r] the way the VPN tab
     * does and returns when all are done (the list re-sorts then). A config
     * whose test was cut short counts as no answer, so the list never stays frozen.
     */
    suspend fun pingRibbonVpnNow(r: Ribbon) = coroutineScope {
        r.configs.forEach { pings[it.id] = TESTING; pingTab[it.id] = 1 }
        r.configs.map { c ->
            async {
                try {
                    pings[c.id] = pingGate.withPermit { pingVpn(c) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    pings[c.id] = Pinger.FAIL
                } finally {
                    if (pings[c.id] == TESTING) pings[c.id] = Pinger.FAIL
                }
                Unit
            }
        }.awaitAll()
    }

    /** Waits until the VPN is up on [cfgId] with its SOCKS port; false after 25 s or if it went off. */
    private suspend fun waitVpnOn(cfgId: String): Boolean = withTimeoutOrNull(25_000) {
        // give the switch a moment to start before an "off" counts as a failure
        delay(1500)
        val st = XrayWin.status.first { (it.on && it.cfgId == cfgId && it.socksPort > 0) || (!it.on && !it.starting) }
        st.on
    } ?: false

    /**
     * 0.2.0 (Android 0.4.8): one auto-ping round. Pings the connected config's
     * ribbon, then moves to the fastest config if it is clearly faster
     * ([AutoSwitch.better]). Same exit IP only (unless [autoAnyIp]): a config
     * whose exit IP is not known yet is tried, its exit IP checked through the
     * new tunnel, and the VPN goes back at once if it differs. The switch is
     * in place (Xray's outbound swapped; adapter, routes and kill switch stay
     * up), so nothing leaks in between. At most three tries per round.
     */
    suspend fun autoPingRound() {
        val xs = XrayWin.status.value
        if (!xs.on || vpnBusy) return
        val r = store.cfg(xs.cfgId)?.first ?: return
        if (r.configs.size < 2) return
        pingRibbonVpnNow(r)
        val now = XrayWin.status.value
        // the user switched, disconnected or turned it off meanwhile: leave it alone
        if (!now.on || now.cfgId != xs.cfgId || vpnBusy || autoPingMin <= 0) return
        val cur = xs.cfgId
        val curIp = exitIps[cur] ?: (if (now.socksPort > 0) Geo.viaSocks(now.socksPort)?.ip else null)?.also { rememberExit(cur, it) }
        val all = r.configs.filter { XrayConfig.problem(it.raw) == null }
            .map { AutoSwitch.Cand(it.id, pings[it.id] ?: Pinger.FAIL, exitIps[it.id]) }
        val curMs = pings[cur]
        for (cand in AutoSwitch.candidates(all, cur, curIp, autoAnyIp).take(3)) {
            if (!AutoSwitch.better(curMs, cand.ms)) break
            val c = store.cfg(cand.id)?.second ?: continue
            connectVpn(c.id)
            if (!waitVpnOn(c.id)) { connectVpn(cur); waitVpnOn(cur); continue }
            val st = XrayWin.status.value
            val ip = Geo.viaSocks(st.socksPort)?.ip
            if (ip != null) rememberExit(c.id, ip)
            if (!autoAnyIp && ip != curIp) {
                // another exit IP (or it could not be checked): back to where we were
                connectVpn(cur); waitVpnOn(cur); continue
            }
            store.selectVpn(c.id)
            toast(tl("پینگ خودکار: رفتن به «${c.name}» (${cand.ms} ms)", "Auto ping: switching to “${c.name}” (${cand.ms} ms)"))
            return
        }
    }

    /**
     * 0.2.0: the timer behind the auto-ping setting. Runs while X1 runs
     * (window or tray), only while the VPN tab is connected; a new connection
     * waits a full interval before its first round.
     */
    fun startAutoPing() = launch {
        var last = System.currentTimeMillis()
        var lastCfg = ""
        while (true) {
            delay(15_000)
            val xs = XrayWin.status.value
            val t = System.currentTimeMillis()
            if (autoPingMin <= 0 || !xs.on || vpnBusy) { last = t; lastCfg = xs.cfgId; continue }
            if (xs.cfgId != lastCfg) { last = t; lastCfg = xs.cfgId; continue }
            if (t - last < autoPingMin * 60_000L) continue
            try { autoPingRound() } catch (e: CancellationException) { throw e } catch (_: Throwable) {}
            last = System.currentTimeMillis()
            lastCfg = XrayWin.status.value.cfgId
        }
    }

    /** Live ping of the connection that is on, and where it comes out. */
    var liveMs by mutableIntStateOf(TESTING)
    /** bumped by a tap on the live ping: pings again at once */
    var liveTick by mutableIntStateOf(0)
    var place by mutableStateOf<Geo.Place?>(null)
    /** the same, for the VPN tab (measured through Xray itself) */
    var vpnMs by mutableIntStateOf(TESTING)
    var vpnPlace by mutableStateOf<Geo.Place?>(null)

    // ---------------------------------------------------------------- connect

    suspend fun entryIp(c: Cfg): String? = withContext(Dispatchers.IO) {
        if (c.host.matches(Regex("""\d+\.\d+\.\d+\.\d+"""))) c.host else Store.resolve4(c.host)
    }

    /** Everything but [keep] goes off first: one connection at a time. */
    private suspend fun othersOff(keep: Int) = withContext(Dispatchers.IO) {
        if (keep != 2 && wg.status.value.upId.isNotEmpty()) wg.down()
        if (keep != 0 && (DnsMode.status.value.on || DnsMode.status.value.starting)) DnsMode.stop()
        // also a kill switch still holding after a drop or a crash: WireGuard and DNS need the internet open
        if (keep != 1 && (XrayWin.status.value.on || XrayWin.status.value.starting || XrayWin.status.value.blocked || app.xo.win.KillSwitch.active)) XrayWin.stop()
    }

    fun startDns(tcp: Boolean, auto: Boolean = false) = safe {
        if (needAdmin()) return@safe
        Crash.mark("DNS connect")
        if (auto) { startAuto(tcp); return@safe }
        // nothing selected: the fastest measured config, else the first one
        val (r, first) = store.cfg(store.state.value.selected)
            ?: autoPick(vpn = false)?.let { c -> store.select(c.id); toast(tl("انتخاب خودکار: «${c.name}»", "Auto select: “${c.name}”")); store.cfg(c.id) }
            ?: run { toast(tl("هنوز ساب یا کانفیگی اضافه نکرده‌اید", "You haven't added a sub or config yet")); return@safe }
        dnsBusy = true
        launch {
            // probe from this computer's own network: a tunnel still up would
            // activate the server's address instead and hide a blocked entry
            othersOff(0)
            // a session already on stays on while the new entry is probed (the probes ask the entry's IP
            // directly, not Windows' DNS): switching never puts the ISP's DNS back in between
            var why = ""
            // the chosen config first, then the rest of its ribbon: the first entry that activates and answers wins
            val tried = HashSet<String>()
            var pick: Pair<Cfg, String>? = null
            for (c in listOf(first) + r.configs.filter { it.id != first.id }) {
                val ip = entryIp(c) ?: continue
                if (!tried.add(ip + "|" + c.key)) continue
                if (tried.size > 8) break
                val err = Tests.entryWorks(ip, c.key, tcp)
                if (err == null) { pick = c to ip; break } else why = "$ip: $err"
            }
            val (c, ip) = pick ?: run {
                toast(if (tried.isEmpty()) tl("آدرس ${first.host} پیدا نشد", "Address ${first.host} not found") else tl("${tried.size} ورودی امتحان شد و هیچ‌کدام وصل نشد. آخرین خطا — $why", "Tried ${tried.size} entries and none connected. Last error — $why") + entryHint(why))
                dnsBusy = false; return@launch
            }
            if (c.id != first.id) { store.select(c.id); toast(tl("«${first.name}» جواب نداد؛ وصل شد به «${c.name}»", "“${first.name}” didn't respond; connected to “${c.name}”")) }
            othersOff(0)
            DnsMode.start(ip, c.key, "${r.name} · ${c.name}", r.hours, tcp)
            dnsBusy = false
        }
    }

    /** Auto: every entry of every ribbon, fastest DNS answer first; the first that activates wins. */
    private fun startAuto(tcp: Boolean) {
        val all = store.state.value.ribbons.flatMap { r -> r.configs.map { r to it } }
        if (all.isEmpty()) { toast(tl("هنوز ساب یا کانفیگی اضافه نکرده‌اید", "You haven't added a sub or config yet")); return }
        dnsBusy = true
        launch {
            othersOff(0)
            var why = ""
            val cands = withContext(Dispatchers.IO) {
                coroutineScope {
                    // one probe per entry address; the activation key comes from its first config
                    val gate = Semaphore(3) // 3 at a time
                    val withIp = all.map { (r, c) -> async { gate.withPermit { Triple(r, c, entryIp(c)) } } }.awaitAll()
                        .filter { it.third != null }.distinctBy { it.third + "|" + it.second.key }
                    val byIp = withIp.map { it.third!! }.distinct()
                        .map { ip -> async { gate.withPermit { ip to Tests.dnsRtt(ip, tcp) } } }.awaitAll().toMap()
                    withIp.filter { (byIp[it.third] ?: -1) >= 0 }.sortedBy { byIp[it.third] }
                        .map { Triple(it, it.third!!, byIp[it.third]!!) }
                }
            }
            var pick: Triple<Triple<Ribbon, Cfg, String?>, String, Int>? = null
            for (c in cands.take(8)) {
                val err = Tests.entryWorks(c.second, c.first.second.key, tcp)
                if (err == null) { pick = c; break } else why = "${c.second}: $err"
            }
            val p = pick ?: run {
                toast(if (cands.isEmpty()) tl("هیچ ورودی‌ای به DNS جواب نداد", "No entry replied to DNS") else tl("${minOf(cands.size, 8)} ورودی امتحان شد و هیچ‌کدام وصل نشد. آخرین خطا — $why", "Tried ${minOf(cands.size, 8)} entries and none connected. Last error — $why") + entryHint(why))
                dnsBusy = false; return@launch
            }
            val (r, c, _) = p.first
            store.select(c.id)
            toast(tl("خودکار: «${c.name}» · ${p.third}ms", "Auto: “${c.name}” · ${p.third}ms"))
            othersOff(0)
            DnsMode.start(p.second, c.key, "${r.name} · ${c.name}", r.hours, tcp)
            dnsBusy = false
        }
    }

    fun stopDns() { launch { withContext(Dispatchers.IO) { DnsMode.stop() } } }

    fun startWg(t: WgTun) = safe {
        if (needAdmin()) return@safe
        Crash.mark("WireGuard connect")
        launch {
            othersOff(2)
            wg.up(t)
        }
    }

    fun stopWg() { launch { wg.down() } }

    fun startVpn() {
        if (needAdmin()) return
        val id = store.state.value.vpnSelected
        if (store.cfg(id) != null) { connectVpn(id); return }
        // nothing selected: the fastest measured config, else the first usable one
        val c = autoPick(vpn = true) ?: run {
            toast(if (store.state.value.ribbons.any { it.configs.isNotEmpty() }) tl("هیچ کانفیگی در VPN قابل استفاده نیست", "No usable config in VPN") else tl("هنوز ساب یا کانفیگی اضافه نکرده‌اید", "You haven't added a sub or config yet")); return
        }
        store.selectVpn(c.id)
        toast(tl("انتخاب خودکار: «${c.name}»", "Auto select: “${c.name}”"))
        connectVpn(c.id)
    }

    /** Starts Xray on [cfgId]; DNS and WireGuard go off first (one tunnel at a time). */
    private fun connectVpn(cfgId: String) = safe {
        Crash.mark("VPN connect")
        val (r, c) = store.cfg(cfgId) ?: run { toast(tl("اول از ساب‌ها یک کانفیگ انتخاب کنید", "First select a config from subs")); return@safe }
        val out = try {
            XrayConfig.outbound(c.raw).toString()
        } catch (e: Exception) {
            toast(e.message ?: tl("این کانفیگ در VPN کار نمی‌کند", "This config doesn't work in VPN")); return@safe
        }
        vpnBusy = true
        launch {
            othersOff(1)
            XrayWin.start(vpnRequest(r.name, c, out))
            vpnBusy = false
        }
    }

    /** What a VPN start needs from the settings and the Store (0.1.2: overrides, learned sites, every server name). */
    private fun vpnRequest(ribbon: String, c: Cfg, out: String): VpnRequest {
        val st = store.state.value
        val now = System.currentTimeMillis()
        // expired learned sites go before they are used
        if (app.xo.xray.LearnedIr.prune(st.learnedIr, now) !== st.learnedIr) store.editLearned { app.xo.xray.LearnedIr.prune(it, now) }
        val ov = try { XrayConfig.Overrides.of(st.alwaysVpn, st.alwaysDirect) } catch (_: Exception) { XrayConfig.Overrides() }
        val learnOn = st.learnIr && iranDirect
        val names = st.ribbons.flatMap { it.configs }.filter { XrayConfig.supported(it.raw) }
            .mapNotNull { cfg -> try { XrayConfig.serverAddress(XrayConfig.outbound(cfg.raw)) } catch (_: Exception) { null } }
        return VpnRequest(c.id, "$ribbon · ${c.name}", c.host, out, iranDirect, killSwitch = killSwitch, blockQuic = blockQuic,
            serverNames = XrayConfig.serverDomains(names), alwaysVpn = st.alwaysVpn, alwaysDirect = st.alwaysDirect,
            split = st.split, learnIr = learnOn, learned = if (learnOn) app.xo.xray.LearnedIr.forConfig(store.state.value.learnedIr, now, ov) else emptyList())
    }

    /** 0.2.8: saves the split tunnel; a running VPN reconnects with it (WireGuard on Windows cannot split by program). */
    fun changeSplit(s: app.xo.data.Split) {
        store.setSplit(s)
        val xs = XrayWin.status.value
        if (xs.on || xs.starting) reconnectVpn(tl("تونل جداگانه ذخیره شد", "Split tunnel saved")) else toast(tl("تونل جداگانه ذخیره شد", "Split tunnel saved"))
    }

    /**
     * 0.2.8: programs to pick from: the running ones with a known path,
     * outside Windows' own folder, by file name. Blocking.
     */
    fun appList(): List<Pair<String, String>> = try {
        ProcessHandle.allProcesses().iterator().asSequence().mapNotNull { it.info().command().orElse(null) }
            .filter { !it.lowercase().startsWith("c:\\windows\\") }
            .map { java.io.File(it).name }.filter { it.endsWith(".exe", true) }
            .distinctBy { it.lowercase() }.sortedBy { it.lowercase() }.map { it to it }.toList()
    } catch (_: Exception) { emptyList() }

    /** Saves the "always VPN" / "always direct" lists; a running VPN reconnects with them. */
    fun changeOverrides(alwaysVpn: String, alwaysDirect: String) {
        store.setOverrides(alwaysVpn, alwaysDirect)
        val xs = XrayWin.status.value
        if (xs.on || xs.starting) reconnectVpn(tl("استثناها ذخیره شد", "Exceptions saved")) else toast(tl("استثناها ذخیره شد", "Exceptions saved"))
    }

    /** Turns learning Iranian sites on/off; a running VPN reconnects. */
    fun changeLearnIr(on: Boolean) {
        store.setLearnIr(on)
        reconnectVpn(if (on) tl("یادگیری خودکار روشن شد", "Auto learning turned on") else tl("یادگیری خودکار خاموش شد", "Auto learning turned off"))
    }

    /** Forgets every learned Iranian site; applied on the next connect (a running VPN reconnects). */
    fun clearLearned() {
        store.clearLearned()
        val xs = XrayWin.status.value
        if (xs.on || xs.starting) reconnectVpn(tl("سایت‌های یادگرفته پاک شد", "Learned sites cleared")) else toast(tl("سایت‌های یادگرفته پاک شد", "Learned sites cleared"))
    }

    fun stopVpn() {
        vpnBusy = false
        launch { withContext(Dispatchers.IO) { XrayWin.stop() } }
    }

    /** Saves the setting; a running VPN reconnects with it. */
    fun changeIranDirect(on: Boolean) {
        iranDirect = on
        Prefs.app.putBoolean("iran_direct", on)
        val xs = XrayWin.status.value
        if (xs.on || xs.starting) {
            // reconnect with the new routing, on the config that is connected now
            connectVpn(if (store.cfg(xs.cfgId) != null) xs.cfgId else store.state.value.vpnSelected)
            toast(if (on) tl("سایت‌های ایرانی مستقیم؛ VPN دوباره وصل می‌شود", "Iranian sites direct; VPN is reconnecting") else tl("همه چیز از VPN؛ VPN دوباره وصل می‌شود", "Everything through VPN; the VPN reconnects"))
        }
    }

    /** Saves the sort-by-ping setting; lists re-order at once, nothing reconnects. */
    fun changeSortByPing(on: Boolean) {
        sortByPing = on
        Prefs.app.putBoolean("sort_by_ping", on)
    }

    /** 0.2.6: shows or hides the usage chart on the subs. */
    fun changeUsageChart(on: Boolean) {
        usageChart = on
        Prefs.app.putBoolean("usage_chart", on)
    }

    /** Saves the kill switch setting; a running VPN restarts with it. */
    fun changeKillSwitch(on: Boolean) {
        killSwitch = on
        Prefs.app.putBoolean("kill_switch", on)
        reconnectVpn(if (on) tl("کیل‌سوییچ روشن شد", "Kill switch turned on") else tl("کیل‌سوییچ خاموش شد", "Kill switch turned off"))
    }

    fun changeBlockQuic(on: Boolean) {
        blockQuic = on
        Prefs.app.putBoolean("block_quic", on)
        reconnectVpn(if (on) tl("QUIC بسته شد", "QUIC blocked") else tl("QUIC باز شد", "QUIC unblocked"))
    }

    private fun reconnectVpn(msg: String) {
        val xs = XrayWin.status.value
        if (xs.on || xs.starting) {
            connectVpn(if (store.cfg(xs.cfgId) != null) xs.cfgId else store.state.value.vpnSelected)
            toast(tl("$msg؛ VPN دوباره وصل می‌شود", "$msg; VPN is reconnecting"))
        }
    }

    /** The diagnostics report: copied to the clipboard and saved next to X1's data. */
    fun report() {
        if (reportBusy) return
        reportBusy = true
        launch {
            try {
                val (text, file) = withContext(Dispatchers.IO) { app.xo.win.Diag.collect() }
                val copied = try {
                    java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(text), null); true
                } catch (_: Throwable) { false }
                toast((if (copied) tl("گزارش کپی شد", "Report copied") else tl("گزارش ساخته شد", "Report created")) + (file?.let { tl(" و در ${it.absolutePath} ذخیره شد", " and saved to ${it.absolutePath}") } ?: ""))
            } finally { reportBusy = false }
        }
    }

    /** 0.2.1: looks for a newer MSI on GitHub; [silent]: say nothing when there is none or it fails. */
    fun checkUpdate(silent: Boolean) {
        if (updateBusy) return
        updateBusy = true
        if (!silent) updateNote = ""
        launch {
            // the snackbar is not there yet right after start
                if (silent) kotlinx.coroutines.delay(4000)
                try {
                val r = withContext(Dispatchers.IO) { app.xo.data.Update.viaVpn(updateProxy()) { p -> app.xo.data.Update.latest(Regex("^win-v\\d"), ".msi", p) } }
                if (r != null && app.xo.data.Update.newer(r.version, app.xo.win.Version.NAME)) {
                    updateRel = r
                    updateNote = tl("نسخه‌ی ${r.version} آمده است", "Version ${r.version} is out") + (r.notes.lineSequence().firstOrNull { it.isNotBlank() }?.let { ": ${it.take(120)}" } ?: "")
                    if (silent) toast(tl("نسخه‌ی تازه‌ی X1 (${r.version}) آمده؛ از تنظیمات نصبش کنید", "A new version of X1 (${r.version}) is out; install it from settings"))
                } else if (!silent) updateNote = tl("X1 به‌روز است (${app.xo.win.Version.NAME})", "X1 is up to date (${app.xo.win.Version.NAME})")
            } catch (e: Exception) {
                if (!silent) updateNote = tl("بررسی نشد: ${e.message ?: e.javaClass.simpleName}", "Check failed: ${e.message ?: e.javaClass.simpleName}")
            } finally { updateBusy = false }
        }
    }

    /**
     * 0.2.1: downloads the new MSI and starts it; X1 turns everything off
     * (DNS settings back, VPN and WireGuard down) and closes, so the installer
     * can replace it. Settings and subs stay.
     */
    /** 0.2.7: X1's VPN or WireGuard is up: the update can go with it or around it (v2rayN's with/without proxy). */
    val updateTwoWays: Boolean get() = XrayWin.tunnelUp()

    fun installUpdate(viaVpn: Boolean = true, exit: () -> Unit = updateExit) {
        val r = updateRel ?: return
        if (updatePct >= 0) return
        updatePct = 0
        val two = updateTwoWays
        updateNote = if (!two) tl("دانلود مستقیم (VPN خاموش است)…", "Downloading directly (VPN is off)…") else if (viaVpn) tl("دانلود از راه VPN…", "Downloading through VPN…") else tl("دانلود بدون VPN…", "Downloading without VPN…")
        launch {
            try {
                val f = java.io.File(java.io.File(Paths.data, "updates"), "X1-windows-${r.version}.msi")
                withContext(Dispatchers.IO) {
                    f.parentFile?.listFiles()?.forEach { if (it.name != f.name) it.delete() }
                    val get = { px: java.net.Proxy? -> app.xo.data.Update.download(r, f, px) { p -> updatePct = p } }
                    when {
                        !two -> get(null)
                        viaVpn -> get(updateProxy())  // Xray's SOCKS; under WireGuard the normal way is the tunnel
                        // around the tunnel: a throwaway Xray bound to the real adapter (the kill switch lets only xray.exe out)
                        else -> XrayWin.direct(proxy = true) { px, _ -> get(px) }
                    }
                }
                updateNote = tl("نصب‌کننده باز می‌شود؛ X1 بسته می‌شود", "Installer is opening; X1 will close")
                withContext(Dispatchers.IO) {
                    ProcessBuilder("msiexec", "/i", f.absolutePath, "/passive", "/norestart").start()
                }
                exit()
            } catch (e: Exception) {
                updateNote = tl("دانلود نشد: ${e.message ?: e.javaClass.simpleName}", "Download failed: ${e.message ?: e.javaClass.simpleName}")
            } finally { updatePct = -1 }
        }
    }

    /** 0.2.5 (Android 0.5.4): the update goes through the VPN's SOCKS while the VPN is on (else straight). */
    private fun updateProxy(): java.net.Proxy? {
        val xs = XrayWin.status.value
        return if (xs.on && xs.socksPort > 0) java.net.Proxy(java.net.Proxy.Type.SOCKS, java.net.InetSocketAddress("127.0.0.1", xs.socksPort)) else null
    }

    /** 0.2.1: set by Main: everything off, then exit (the same as the tray's exit). */
    var updateExit: () -> Unit = {}

    val anyOn: Boolean get() = DnsMode.status.value.on || XrayWin.status.value.on || XrayWin.status.value.blocked || wg.status.value.upId.isNotEmpty()

    /** Turns everything off (DNS settings go back, WireGuard service removed). Blocking. */
    fun allOffBlocking() {
        try { DnsMode.stop() } catch (_: Throwable) {}
        try { XrayWin.stop() } catch (_: Throwable) {}
        try { kotlinx.coroutines.runBlocking { wg.down() } } catch (_: Throwable) {}
    }

    companion object { const val TESTING = -2 }
}

/** Port 80 of the entry is blocked: that is the user's network, not the app (known for some entries in Iran). */
fun entryHint(why: String) =
    if ((why.contains("پورت ۸۰") || why.contains("port 80", ignoreCase = true))) tl("\nورودی روی شبکه شما در دسترس نیست؛ ورودی دیگری از سرور ایران امتحان کنید", "\nThe entry isn't reachable on your network; try another entry from the Iran server") else ""
