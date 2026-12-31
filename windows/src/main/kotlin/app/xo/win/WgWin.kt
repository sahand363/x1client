package app.xo.win

import app.xo.data.tl
import app.xo.data.WgTun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Base64

data class WgStatus(val upId: String = "", val busy: Boolean = false, val rx: Long = 0, val tx: Long = 0, val handshake: Long = 0, val note: String = "")

/**
 * The WireGuard tab on Windows, on the official WireGuard for Windows
 * (wireguard.exe, from the signed MSI, bundled): "/installtunnelservice"
 * runs the tunnel as a Windows service (WireGuardTunnel$X1) on WireGuardNT,
 * the same engine as the WireGuard app; "wg.exe show X1 dump" gives traffic
 * and handshakes. The tunnel keeps running if X1 closes; X1 picks it up again
 * at the next start, like the Android app does.
 */
object WgWin {
    const val TUNNEL = "X1"
    val status = MutableStateFlow(WgStatus())

    private val wireguard get() = Paths.binFile("wireguard.exe")
    private val wg get() = Paths.binFile("wg.exe")
    private val conf get() = File(File(Paths.state, "wg"), "$TUNNEL.conf")
    fun available() = wireguard.exists() && wg.exists()

    suspend fun up(t: WgTun) = withContext(Dispatchers.IO) {
        status.value = status.value.copy(busy = true, note = "")
        val err = upNow(t)
        status.value = if (err == null) { Prefs.app.putString("wg_up", t.id); WgStatus(upId = t.id) } else WgStatus(note = err)
    }

    private suspend fun upNow(t: WgTun): String? {
        if (!available()) return tl("wireguard.exe کنار برنامه نیست", "wireguard.exe isn't next to the app")
        if (Paths.isWindows && !Elevation.isAdmin) return tl("برای وایرگارد باید X1 با دسترسی Administrator اجرا شود", "WireGuard needs X1 to run as Administrator")
        WgConf.check(t.conf)?.let { return tl("فایل وایرگارد درست نیست: $it", "Invalid WireGuard file: $it") }
        uninstall()
        conf.parentFile.mkdirs()
        conf.writeText(t.conf.replace("\r\n", "\n").replace("\n", "\r\n"))
        val r = Shell.run(listOf(wireguard.absolutePath, "/installtunnelservice", conf.absolutePath), 60_000, Paths.bin)
        if (!r.ok) { conf.delete(); return tl("وایرگارد روشن نشد: ${r.out.trim().ifEmpty { "کد ${r.code}" }}", "WireGuard didn't start: ${r.out.trim().ifEmpty { "code ${r.code}" }}") }
        // the service needs a moment; it is up once wg.exe can talk to it
        for (i in 0 until 30) {
            if (dump() != null) return null
            delay(500)
        }
        uninstall()
        return tl("سرویس وایرگارد بالا نیامد", "WireGuard service didn't start")
    }

    suspend fun down() = withContext(Dispatchers.IO) {
        if (status.value.upId.isEmpty() && !conf.exists()) { status.value = WgStatus(); return@withContext }
        uninstall()
        Prefs.app.remove("wg_up")
        status.value = WgStatus()
    }

    private fun uninstall() {
        if (wireguard.exists()) Shell.run(listOf(wireguard.absolutePath, "/uninstalltunnelservice", TUNNEL), 30_000, Paths.bin)
        conf.delete() // it holds the private key
    }

    /** Traffic and last handshake of the running tunnel; also notices a tunnel that went down. */
    suspend fun poll() = withContext(Dispatchers.IO) {
        if (status.value.upId.isEmpty() || status.value.busy) return@withContext
        val d = dump()
        if (d == null) {
            // one more try before calling it down (wg.exe can miss while the service restarts)
            delay(800)
            if (dump() == null && status.value.upId.isNotEmpty()) {
                Prefs.app.remove("wg_up"); status.value = WgStatus(note = tl("وایرگارد قطع شد", "WireGuard disconnected"))
            }
            return@withContext
        }
        status.value = status.value.copy(rx = d.rx, tx = d.tx, handshake = d.handshake)
    }

    /** At start-up: a tunnel may still be running from before. */
    suspend fun sync() = withContext(Dispatchers.IO) {
        val id = Prefs.app.getString("wg_up")
        if (id.isEmpty() || !available()) return@withContext
        val d = dump()
        if (d != null) status.value = WgStatus(upId = id, rx = d.rx, tx = d.tx, handshake = d.handshake) else Prefs.app.remove("wg_up")
    }

    private fun dump(): Stats? {
        if (!wg.exists()) return null
        val r = Shell.run(listOf(wg.absolutePath, "show", TUNNEL, "dump"), 8000, Paths.bin)
        return if (r.ok) parseDump(r.out) else null
    }

    data class Stats(val rx: Long, val tx: Long, val handshake: Long)

    /**
     * "wg show <if> dump": the interface line (private key, public key,
     * listen port, fwmark), then one line per peer: public key, preshared key,
     * endpoint, allowed ips, latest handshake (unix seconds), rx, tx, keepalive.
     */
    fun parseDump(text: String): Stats? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        var rx = 0L; var tx = 0L; var hs = 0L
        for (l in lines.drop(1)) {
            val f = l.split('\t')
            if (f.size < 8) continue
            hs = maxOf(hs, (f[4].toLongOrNull() ?: 0L) * 1000)
            rx += f[5].toLongOrNull() ?: 0L
            tx += f[6].toLongOrNull() ?: 0L
        }
        return Stats(rx, tx, hs)
    }
}

/** Checks a WireGuard .conf before it is handed to wireguard.exe (the Android app uses wireguard-android's parser). */
object WgConf {
    private fun key(v: String) = try { Base64.getDecoder().decode(v.trim()).size == 32 } catch (_: Exception) { false }

    /** null when fine, else what is wrong (in Persian, shown to the user). */
    fun check(conf: String): String? {
        var section = ""
        var ifaces = 0
        val peers = mutableListOf<MutableMap<String, String>>()
        val iface = mutableMapOf<String, String>()
        for (raw in conf.lines()) {
            val l = raw.substringBefore('#').trim()
            if (l.isEmpty()) continue
            if (l.startsWith("[") && l.endsWith("]")) {
                section = l.drop(1).dropLast(1).trim().lowercase()
                when (section) {
                    "interface" -> ifaces++
                    "peer" -> peers += mutableMapOf()
                    else -> return tl("بخش ناشناخته: $l", "Unknown section: $l")
                }
                continue
            }
            if (!l.contains('=')) return tl("خط نامفهوم: $l", "Unreadable line: $l")
            val k = l.substringBefore('=').trim().lowercase()
            val v = l.substringAfter('=').trim()
            when (section) {
                "interface" -> iface[k] = v
                "peer" -> peers.last()[k] = v
                else -> return tl("خط بیرون از [Interface] و [Peer]: $l", "Line outside [Interface] and [Peer]: $l")
            }
        }
        if (ifaces != 1) return tl("باید دقیقاً یک [Interface] داشته باشد", "Must have exactly one [Interface]")
        val pk = iface["privatekey"] ?: return tl("PrivateKey ندارد", "No PrivateKey")
        if (!key(pk)) return tl("PrivateKey درست نیست", "Invalid PrivateKey")
        val addr = iface["address"] ?: return tl("Address ندارد", "No Address")
        if (addr.split(',').map { it.trim() }.any { !it.matches(Regex("""[0-9a-fA-F:.]+(/\d{1,3})?""")) }) return tl("Address درست نیست: $addr", "Invalid Address: $addr")
        iface["listenport"]?.let { if (it.toIntOrNull() !in 0..65535) return tl("ListenPort درست نیست", "Invalid ListenPort") }
        iface["mtu"]?.let { if (it.toIntOrNull() !in 576..65535) return tl("MTU درست نیست", "Invalid MTU") }
        if (peers.isEmpty()) return tl("[Peer] ندارد", "No [Peer]")
        for (p in peers) {
            val pub = p["publickey"] ?: return tl("PublicKey ندارد", "No PublicKey")
            if (!key(pub)) return tl("PublicKey درست نیست", "Invalid PublicKey")
            p["presharedkey"]?.let { if (!key(it)) return tl("PresharedKey درست نیست", "Invalid PresharedKey") }
            if (p["allowedips"].isNullOrBlank()) return tl("AllowedIPs ندارد", "No AllowedIPs")
            p["endpoint"]?.let { ep ->
                val port = ep.substringAfterLast(':').toIntOrNull()
                if (port == null || port !in 1..65535 || ep.substringBeforeLast(':').isBlank()) return tl("Endpoint درست نیست: $ep", "Invalid Endpoint: $ep")
            }
            p["persistentkeepalive"]?.let { if (it != "off" && it.toIntOrNull() !in 0..65535) return tl("PersistentKeepalive درست نیست", "Invalid PersistentKeepalive") }
        }
        return null
    }
}
