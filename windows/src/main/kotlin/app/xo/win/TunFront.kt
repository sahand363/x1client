package app.xo.win

import app.xo.data.Split
import app.xo.data.tl
import app.xo.xray.XrayConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 0.6.3: the Windows TUN adapter run by sing-box (x1-tun.exe), in front of
 * Xray, the way MasirVPN does it. Xray keeps every protocol and all of X1's
 * routing; sing-box only runs the virtual adapter and hands each connection
 * to Xray's local SOCKS port with its domain.
 *
 * Why: with Xray's own TUN on the user's PC behind PolNet (a Wintun tunnel
 * that carries the internet), X1 "connected" but Windows' traffic never got
 * through the adapter. MasirVPN had the same problem and fixed it with:
 *  - sing-box for the adapter, Xray behind it on SOCKS;
 *  - fake-IP DNS inside sing-box (IPv4 only, AAAA answered empty), so
 *    names reach Xray and the server, never Windows' resolver;
 *  - the real way out handed to sing-box (default_interface) instead of its
 *    own detection, which finds nothing behind another VPN's split routes;
 *  - strict_route off when that way out is itself a tunnel, since strict
 *    routing also walls off the other tunnel's own traffic;
 *  - Xray's own connections kept off the adapter (bound to the way out, and
 *    by process name as a second net; server IPs excluded from the routes).
 *
 * Only x1-tun.exe missing (an old package) falls back to Xray's own TUN.
 */
object TunFront {
    const val EXE = "x1-tun.exe"
    /** adapter names: the next one when a broken adapter from an earlier run holds the name */
    val NAMES = listOf(XrayConfig.TUN_NAME, "X1-2", "X1-3")
    fun isOurName(alias: String) = NAMES.any { it.equals(alias, true) }

    val exe: File get() = Paths.binFile(EXE)
    fun available() = exe.exists()

    private val cfgFile get() = File(Paths.data, "tun-run.json")
    private val cacheFile get() = File(Paths.data, "tun-cache.db")
    private val pidFile get() = File(Paths.state, "tun.pid")

    @Volatile private var proc: Process? = null
    @Volatile private var stopping = false
    @Volatile private var nameIdx = 0
    private val tail = ArrayDeque<String>()
    /** called when sing-box exits on its own (not by [stop]) */
    @Volatile var onExit: ((String) -> Unit)? = null

    fun running() = proc?.isAlive == true
    fun adapterName() = NAMES[nameIdx]
    fun log(): String = synchronized(tail) { tail.joinToString("\n") }

    /** What sing-box is started with (pure: unit-tested). */
    data class Options(
        val socksPort: Int,
        /** Xray's SOCKS port whose connections always go direct (split-off programs); 0 = none */
        val directPort: Int = 0,
        /** the real way out (its alias); "" = sing-box detects it */
        val outIface: String = "",
        /** the way out is itself a tunnel (PolNet, WireGuard...): strict_route off */
        val overVpn: Boolean = false,
        /** server IPs kept off the adapter (Xray reaches them on Windows' normal route) */
        val excludeIps: List<String> = emptyList(),
        val split: Split = Split(),
        val name: String = XrayConfig.TUN_NAME,
        val cacheFile: String? = null,
        val mtu: Int = 9000,
    )

    fun config(o: Options): String {
        val splitApps = if (o.split.active) o.split.apps.map { Split.winProcess(it) }.filter { it.isNotEmpty() }.distinct() else emptyList()
        val only = splitApps.isNotEmpty() && o.split.mode == Split.Mode.ONLY
        val except = splitApps.isNotEmpty() && o.split.mode == Split.Mode.EXCEPT
        val hasDirect = o.directPort > 0
        val dns = JSONObject()
            .put("servers", JSONArray()
                // IPv4 only: fake IPv6 sits in fc00::/7, counted as private, and browsers try IPv6 first
                .put(JSONObject().put("type", "fakeip").put("tag", "fake").put("inet4_range", "198.18.0.0/15"))
                .put(JSONObject().put("type", "local").put("tag", "local")))
            .put("rules", JSONArray()
                .put(JSONObject().put("query_type", JSONArray().put("A")).put("server", "fake"))
                .put(JSONObject().put("query_type", JSONArray(listOf("AAAA", "HTTPS", "SVCB"))).put("action", "predefined").put("rcode", "NOERROR")))
            .put("final", "local")
        val tun = JSONObject()
            .put("type", "tun").put("tag", "tun-in")
            .put("interface_name", o.name)
            .put("address", JSONArray().put(XrayConfig.TUN_GATEWAY4))
            .put("mtu", o.mtu)
            .put("auto_route", true)
            .put("strict_route", !o.overVpn)
            .put("stack", "mixed")
        val excl = o.excludeIps.filter { XrayConfig.isIpLiteral(it) && !it.contains(':') }.map { "$it/32" }.distinct()
        if (excl.isNotEmpty()) tun.put("route_exclude_address", JSONArray(excl))
        val outbounds = JSONArray()
            .put(JSONObject().put("type", "socks").put("tag", "xray").put("server", "127.0.0.1").put("server_port", o.socksPort).put("version", "5"))
        if (hasDirect) outbounds.put(JSONObject().put("type", "socks").put("tag", "xray-direct").put("server", "127.0.0.1").put("server_port", o.directPort).put("version", "5"))
        outbounds.put(JSONObject().put("type", "direct").put("tag", "direct"))
        val rules = JSONArray()
            .put(JSONObject().put("action", "sniff"))
            .put(JSONObject().put("protocol", "dns").put("action", "hijack-dns"))
            // Xray's own connections (normally bound to the way out, so they never come here)
            .put(JSONObject().put("process_name", JSONArray().put("xray.exe")).put("outbound", "direct"))
        if (hasDirect && except) rules.put(JSONObject().put("process_name", JSONArray(splitApps)).put("outbound", "xray-direct"))
        if (only) rules.put(JSONObject().put("process_name", JSONArray(splitApps)).put("outbound", "xray"))
        val route = JSONObject()
            .put("rules", rules)
            // everything else goes to Xray, which decides direct (Iranian sites, LAN, "always direct") or the server
            .put("final", if (only && hasDirect) "xray-direct" else "xray")
            .put("find_process", true)
            .put("default_domain_resolver", "local")
        if (o.outIface.isNotBlank()) route.put("default_interface", o.outIface) else route.put("auto_detect_interface", true)
        val root = JSONObject()
            .put("log", JSONObject().put("level", "warn").put("timestamp", true))
            .put("dns", dns)
            .put("inbounds", JSONArray().put(tun))
            .put("outbounds", outbounds)
            .put("route", route)
        if (o.cacheFile != null) root.put("experimental", JSONObject().put("cache_file",
            JSONObject().put("enabled", true).put("path", o.cacheFile).put("store_fakeip", true)))
        return root.toString(2)
    }

    /**
     * Starts sing-box; null once it says it started (the adapter and its
     * routes are up), else why not. A name held by a broken adapter from an
     * earlier run gets the next name (up to two retries).
     */
    fun start(o: Options, isCurrent: () -> Boolean): String? {
        var tries = 0
        while (true) {
            val err = startOnce(o.copy(name = NAMES[nameIdx], cacheFile = cacheFile.absolutePath), isCurrent) ?: return null
            if (tries < 2 && err.contains("already exists", true)) {
                tries++
                Timeline.add(tl("آداپتور ${NAMES[nameIdx]} از اجرای قبلی گیر کرده؛ با نام بعدی", "Adapter ${NAMES[nameIdx]} is stuck from an earlier run; trying the next name"))
                removeGhosts()
                nameIdx = (nameIdx + 1) % NAMES.size
                continue
            }
            return err
        }
    }

    private fun startOnce(o: Options, isCurrent: () -> Boolean): String? {
        stop()
        cfgFile.writeText(config(o))
        synchronized(tail) { tail.clear() }
        val pb = ProcessBuilder(exe.absolutePath, "run", "-c", cfgFile.absolutePath, "-D", Paths.data.absolutePath)
            .directory(Paths.bin).redirectErrorStream(true)
        val p = pb.start()
        proc = p
        try { pidFile.writeText("${p.pid()}\n${exe.absolutePath}") } catch (_: Exception) {}
        val startedFlag = java.util.concurrent.atomic.AtomicBoolean(false)
        Thread({
            try {
                p.inputStream.bufferedReader().forEachLine { l ->
                    if (l.contains("sing-box started")) startedFlag.set(true)
                    synchronized(tail) { tail.addLast(l); while (tail.size > 200) tail.removeFirst() }
                }
            } catch (_: Exception) {}
        }, "tun-log").apply { isDaemon = true; start() }
        // the adapter and its routes take a moment (up to ~15 s on a busy Windows)
        val until = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < until) {
            if (!isCurrent()) { stop(); return "cancelled" }
            if (!p.isAlive) { proc = null; return lastError() ?: "sing-box exited (${p.exitValue()})" }
            if (startedFlag.get()) break
            Thread.sleep(200)
        }
        if (!startedFlag.get()) { stop(); return tl("آداپتور sing-box در ۲۰ ثانیه آماده نشد", "sing-box's adapter wasn't ready within 20 seconds") + (lastError()?.let { ": $it" } ?: "") }
        Thread({
            p.waitFor()
            if (stopping || proc !== p) return@Thread
            proc = null
            try { pidFile.delete() } catch (_: Exception) {}
            onExit?.invoke(lastError() ?: "code ${p.exitValue()}")
        }, "tun-watch").apply { isDaemon = true; start() }
        return null
    }

    fun lastError(): String? {
        val lines = synchronized(tail) { tail.toList() }
        val bad = lines.filter { l -> listOf("ERROR", "FATAL", "error", "failed", "already exists").any { l.contains(it) } }
        return bad.ifEmpty { lines }.takeLast(2).joinToString("\n").trim().ifEmpty { null }
    }

    /** Stops sing-box; it removes its adapter and routes on the way out. Blocking (a few seconds at most). */
    fun stop() {
        val p = proc ?: return
        stopping = true
        try {
            if (Paths.isWindows && p.isAlive) Shell.ps(XrayWin.ctrlC(p.pid()), 10_000)
            val deadline = System.currentTimeMillis() + 4000
            while (p.isAlive && System.currentTimeMillis() < deadline) Thread.sleep(100)
            if (p.isAlive) p.destroyForcibly().waitFor(3, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: Exception) {
        } finally {
            proc = null; stopping = false
            try { pidFile.delete() } catch (_: Exception) {}
        }
    }

    /** At start-up: a sing-box of ours left by a crash is stopped. */
    fun cleanupStale() {
        val f = pidFile
        if (!f.exists()) return
        try {
            val pid = f.readLines().firstOrNull()?.trim()?.toLongOrNull()
            if (pid != null) ProcessHandle.of(pid).ifPresent { h ->
                val cmd = h.info().command().orElse("")
                if (h.isAlive && File(cmd).name.equals(EXE, true)) h.destroyForcibly()
            }
        } catch (_: Exception) {}
        f.delete()
    }

    /** Removes X1 adapters Windows still lists but can't use (left by a killed sing-box), so their names are free again. */
    private fun removeGhosts() {
        if (!Paths.isWindows) return
        val names = NAMES.joinToString(",") { "'$it'" }
        try {
            Shell.ps("Get-PnpDevice -Class Net -ErrorAction SilentlyContinue | Where-Object { @($names) -contains \$_.FriendlyName -and \$_.Status -ne 'OK' } | ForEach-Object { pnputil /remove-device \"\$(\$_.InstanceId)\" | Out-Null }", 15_000)
        } catch (_: Exception) {}
        Thread.sleep(1000)
    }
}
