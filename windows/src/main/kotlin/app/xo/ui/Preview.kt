package app.xo.ui

import app.xo.data.tl
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import app.xo.data.Cfg
import app.xo.data.Ribbon
import app.xo.data.Store
import app.xo.data.WgTun
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/**
 * Renders the tabs to PNG files without a window (gradle renderPreview), to
 * check the layout, RTL and the Persian font on any machine. Sample data only.
 */
fun main(args: Array<String>) {
    val out = File(args.firstOrNull() ?: "build/preview").also { it.mkdirs() }
    val dir = File(out, "data").also { it.deleteRecursively(); it.mkdirs() }
    System.setProperty("x1.data", dir.absolutePath)
    val store = Store(dir)
    val v1 = "vless://11111111-2222-3333-4444-555555555555@203.0.113.5:443?security=reality&pbk=K&sni=www.speedtest.net&type=tcp#DE-1"
    store.edit {
        it.copy(
            ribbons = listOf(
                Ribbon("r1", "01", "https://panel.example.com/sub/AbCdEf123456", listOf(
                    Cfg("c1", tl("آلمان ۱", "Germany 1"), "VLESS", "203.0.113.5", 443, "k", v1),
                    Cfg("c2", "Iran-entry", "VLESS", "198.51.100.7", 443, "k", v1.replace("203.0.113.5", "198.51.100.7")),
                    Cfg("c3", "tuic test", "TUIC", "198.51.100.9", 443, "k", "tuic://u:p@198.51.100.9:443#t"),
                ), entries = listOf("198.51.100.7"), hours = 24, usage = previewUsage()),
                Ribbon("r2", "Personal", "", listOf(
                    Cfg("c4", "🇳🇱 Amsterdam", "VLESS · ws · tls", "nl.example.net", 443, "k", v1),
                    Cfg("c5", "🇫🇮 Helsinki", "Trojan · tls", "fi.example.net", 8443, "k", v1),
                )),
                Ribbon("r3", "Free Servers", "https://free.example.org/sub"),
            ),
            tunnels = listOf(WgTun("w1", "01 · gaming", "[Interface]\nPrivateKey = x\nAddress = 10.0.0.2/32\n\n[Peer]\nPublicKey = y\nAllowedIPs = 0.0.0.0/0\nEndpoint = 203.0.113.5:51820\n", "r1")),
            selected = "c1",
        )
    }
    val vm = Vm(store, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
    vm.pings["c1"] = 84; vm.pings["c2"] = 640; vm.pings["c3"] = -1; vm.pings["w1"] = 120
    for ((i, name) in listOf(0 to "dns", 1 to "vpn", 2 to "wireguard", 3 to "settings", 4 to "en-vpn", 5 to "en-settings")) {
        app.xo.data.Lang.en = i >= 4
        vm.tab = if (i >= 3) 1 else i
        vm.settingsOpen = i == 3 || i == 5
        val scene = ImageComposeScene(470 * 2, 880 * 2, Density(2f)) {
            CompositionLocalProvider(LocalAppVisible provides mutableStateOf(false)) {
                XoTheme { Root(vm, null, onExit = {}) }
            }
        }
        var img = scene.render(0)
        for (t in 1..40) img = scene.render(t * 50_000_000L)
        File(out, "$name.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }
    println("preview written to $out")
    kotlin.system.exitProcess(0)
}

/** Sample traffic for the preview: a week of readings, about 1 to 5 GB a day. */
private fun previewUsage(): app.xo.data.Usage {
    val g = 1L shl 30
    val today = app.xo.data.Usage.today()
    var up = 2 * g; var down = 10 * g
    val days = (6 downTo 0).map { k ->
        up += (listOf(3, 6, 2, 8, 5, 4, 3)[k] * g) / 10; down += listOf(2, 5, 3, 4, 2, 3, 1)[k] * g
        app.xo.data.Usage.Day(today - k, up, down, up0 = if (k == 6) 2 * g else up, down0 = if (k == 6) 10 * g else down)
    }
    return app.xo.data.Usage(up, down, 250 * g, 0, System.currentTimeMillis(), days)
}
