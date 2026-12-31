package app.xo.dns

import app.xo.data.tl
import app.xo.win.DnsMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

data class TestItem(val title: String, val ok: Boolean?, val detail: String)

/**
 * Checks the whole path, from reaching the entry to Windows' own DNS.
 * Windows copy of app/.../dns/Tests.kt: the Private DNS check of Android is
 * replaced by a look at the adapters X1 changed.
 */
object Tests {
    /** null when [ip] activates and answers DNS; otherwise why not. */
    suspend fun entryWorks(ip: String, key: String, tcp: Boolean): String? = withContext(Dispatchers.IO) {
        DnsMode.activate(ip, key)?.let { return@withContext it }
        val q = DnsWire.queryA(DnsWire.CHECK_HOST)
        fun ok(r: ByteArray?) = r != null && DnsWire.parse(r)?.let { it.rcode == 0 && ip in it.ips } == true
        val good = (!tcp && try { ok(DnsWire.udp(ip, q, 2500)) } catch (_: Exception) { false }) ||
            try { ok(DnsWire.tcp(ip, q, 4000)) } catch (_: Exception) { false }
        if (good) null else tl("فعال شد ولی DNS ورودی جواب درست نداد", "Activated but the entry DNS didn't answer correctly")
    }

    /** Round trip of one DNS question to the entry: the live ping while DNS is on. */
    fun dnsRtt(ip: String, tcp: Boolean): Int = try {
        val q = DnsWire.queryA(DnsWire.CHECK_HOST)
        val t0 = System.nanoTime()
        val r = (if (tcp) null else try { DnsWire.udp(ip, q, 2000) } catch (_: Exception) { null }) ?: DnsWire.tcp(ip, q, 3000)
        if (r == null) -1 else ((System.nanoTime() - t0) / 1_000_000).toInt().coerceAtLeast(1)
    } catch (_: Exception) {
        -1
    }

    suspend fun run(ip: String, key: String): List<TestItem> = withContext(Dispatchers.IO) {
        val out = mutableListOf<TestItem>()
        val st = DnsMode.status.value
        val on = st.on && st.entry == ip

        // 1. the entry answers at all
        val reach = try {
            Socket().use { it.connect(InetSocketAddress(ip, 80), 5000) }; true
        } catch (_: Exception) { false }
        out += TestItem(tl("رسیدن به ورودی", "Reaching the entry"), reach, if (reach) tl("$ip پورت ۸۰ باز است", "$ip port 80 is open") else tl("$ip روی پورت ۸۰ جواب نمی‌دهد", "$ip doesn't respond on port 80"))

        // 2. activation
        val act = if (reach) DnsMode.activate(ip, key) else tl("ورودی در دسترس نیست", "Entry is unreachable")
        out += TestItem(tl("فعال‌سازی", "Activation"), act == null, act ?: tl("این شبکه فعال شد", "This network is enabled"))

        // 3. the entry's DNS, asked directly (UDP, then TCP)
        val q = DnsWire.queryA(DnsWire.CHECK_HOST)
        val udp = try { DnsWire.parse(DnsWire.udp(ip, q, 3000)!!) } catch (_: Exception) { null }
        if (udp != null) {
            val udpOk = udp.rcode == 0 && ip in udp.ips
            out += TestItem(tl("DNS ورودی (UDP)", "Entry DNS (UDP)"), udpOk, when {
                udpOk -> tl("جواب درست: $ip", "Correct answer: $ip")
                udp.rcode == 5 -> tl("ورودی جواب را رد کرد: این آدرس فعال نیست", "Entry rejected the reply: this address isn't active")
                else -> tl("جواب نامعمول (کد ${udp.rcode})", "Unusual answer (code ${udp.rcode})")
            })
        } else {
            val tcp = try { DnsWire.parse(DnsWire.tcp(ip, q, 5000)!!) } catch (_: Exception) { null }
            val ok = tcp != null && tcp.rcode == 0 && ip in tcp.ips
            out += TestItem(tl("DNS ورودی", "Entry DNS"), ok, if (ok) tl("UDP 53 بسته است ولی TCP کار می‌کند؛ حالت TCP را روشن کنید (X1 خودش هم می‌رود)", "UDP 53 is blocked but TCP works; turn on TCP mode (X1 switches by itself too)") else tl("پورت ۵۳ ورودی جواب نمی‌دهد", "Entry port 53 doesn't respond"))
        }

        // 4 & 5. Windows' own DNS and a web request, only while DNS is on
        if (on) {
            out += TestItem(
                tl("کارت‌های شبکه", "Network adapters"), st.adapters.isNotEmpty(),
                if (st.adapters.isNotEmpty()) tl("DNS این‌ها روی ${if (st.local) "X1 (127.0.0.1)" else ip} است: ", "DNS of these is set to ${if (st.local) "X1 (127.0.0.1)" else ip}: ") + st.adapters.joinToString(tl("، ", ", ")) else tl("DNS هیچ کارتی عوض نشده", "No adapter's DNS has been changed")
            )
            val sys = try { InetAddress.getAllByName(DnsWire.CHECK_HOST).map { it.hostAddress } } catch (_: Exception) { emptyList() }
            val sysOk = ip in sys
            out += TestItem(tl("DNS ویندوز", "Windows DNS"), sysOk, if (sysOk) tl("ویندوز از ورودی جواب می‌گیرد", "Windows gets replies from the entry") else tl("ویندوز هنوز از DNS دیگری می‌پرسد", "Windows still asks another DNS"))
            val web = try {
                val c = URL("http://${DnsWire.CHECK_HOST}/").openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
                c.connectTimeout = 6000; c.readTimeout = 6000
                val t = c.inputStream.bufferedReader().readLine() ?: ""
                c.disconnect(); t
            } catch (e: Exception) { "" }
            out += TestItem(tl("مسیر وب", "Web path"), web.startsWith("XO-OK"), when {
                web.startsWith("XO-OK") -> tl("صفحه‌ی تست از ورودی باز شد", "Test page opened from the entry")
                web.startsWith("XO-NOACT") -> tl("به ورودی رسید ولی این آدرس فعال نیست", "Reached the entry but this address isn't active")
                else -> tl("صفحه‌ی تست باز نشد", "Test page didn't open")
            })
        } else {
            out += TestItem(tl("DNS ویندوز", "Windows DNS"), null, tl("برای این تست اول DNS را روشن کنید", "Turn DNS on first for this test"))
        }
        out
    }
}
