package app.xo.dns

import app.xo.data.tl
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

data class TestItem(val title: String, val ok: Boolean?, val detail: String)

/** Checks the whole path, from reaching the entry to the phone's own DNS. */
object Tests {
    /** Quick check before connecting: the entry activates this network and its DNS answers. */
    /** null when [ip] activates and answers DNS; otherwise why not. */
    suspend fun entryWorks(ip: String, key: String, tcp: Boolean): String? = withContext(Dispatchers.IO) {
        DnsVpnService.activate(ip, key)?.let { return@withContext it }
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

    suspend fun run(ctx: Context, ip: String, key: String): List<TestItem> = withContext(Dispatchers.IO) {
        val out = mutableListOf<TestItem>()
        val on = DnsVpnService.status.value.on && DnsVpnService.status.value.entry == ip

        // 1. the entry answers at all
        val reach = try {
            Socket().use { it.connect(InetSocketAddress(ip, 80), 5000) }; true
        } catch (_: Exception) { false }
        out += TestItem(tl("رسیدن به ورودی", "Reaching the entry"), reach, if (reach) tl("$ip پورت ۸۰ باز است", "$ip port 80 is open") else tl("$ip روی پورت ۸۰ جواب نمی‌دهد", "$ip doesn't respond on port 80"))

        // 2. activation
        val act = if (reach) DnsVpnService.activate(ip, key) else tl("ورودی در دسترس نیست", "Entry is unreachable")
        out += TestItem(tl("فعال‌سازی", "Activation"), act == null, act ?: tl("این شبکه فعال شد", "This network is enabled"))

        // 3. the entry's DNS, asked directly (UDP, then TCP)
        val q = DnsWire.queryA(DnsWire.CHECK_HOST)
        var udpOk = false
        val udp = try { DnsWire.parse(DnsWire.udp(ip, q, 3000)!!) } catch (_: Exception) { null }
        if (udp != null) {
            udpOk = udp.rcode == 0 && ip in udp.ips
            out += TestItem(tl("DNS ورودی (UDP)", "Entry DNS (UDP)"), udpOk, when {
                udpOk -> tl("جواب درست: $ip", "Correct answer: $ip")
                udp.rcode == 5 -> tl("ورودی جواب را رد کرد: این آدرس فعال نیست", "Entry rejected the reply: this address isn't active")
                else -> tl("جواب نامعمول (کد ${udp.rcode})", "Unusual answer (code ${udp.rcode})")
            })
        } else {
            val tcp = try { DnsWire.parse(DnsWire.tcp(ip, q, 5000)!!) } catch (_: Exception) { null }
            val ok = tcp != null && tcp.rcode == 0 && ip in tcp.ips
            out += TestItem(tl("DNS ورودی", "Entry DNS"), ok, if (ok) tl("UDP 53 بسته است ولی TCP کار می‌کند؛ X1 خودش به TCP می‌رود", "UDP 53 is blocked but TCP works; X1 switches to TCP itself") else tl("پورت ۵۳ ورودی جواب نمی‌دهد", "Entry port 53 doesn't respond"))
        }

        // 4. Private DNS
        val pd = PrivateDns.mode(ctx)
        out += when {
            pd != "hostname" -> TestItem(tl("Private DNS گوشی", "Phone's Private DNS"), true, tl("مزاحم نیست ($pd)", "Not in the way ($pd)"))
            on && PrivateDns.canWrite(ctx) -> TestItem(tl("Private DNS گوشی", "Phone's Private DNS"), true, tl("X1 موقتاً خاموشش کرده", "X1 has temporarily turned it off"))
            else -> TestItem(tl("Private DNS گوشی", "Phone's Private DNS"), false, tl("روی «${PrivateDns.host(ctx)}» است و DNS را دور می‌زند", "Set to “${PrivateDns.host(ctx)}” and bypasses DNS"))
        }

        // 5 & 6. the phone's own DNS and a web request, only while DNS is on
        if (on) {
            val sys = try { InetAddress.getAllByName(DnsWire.CHECK_HOST).map { it.hostAddress } } catch (_: Exception) { emptyList() }
            val sysOk = ip in sys
            out += TestItem(tl("DNS گوشی", "Phone DNS"), sysOk, if (sysOk) tl("گوشی از ورودی جواب می‌گیرد", "Phone gets replies from the entry") else tl("گوشی هنوز از DNS دیگری می‌پرسد", "Phone still asks another DNS"))
            val web = try {
                val c = URL("http://${DnsWire.CHECK_HOST}/").openConnection() as HttpURLConnection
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
            out += TestItem(tl("DNS گوشی", "Phone DNS"), null, tl("برای این تست اول DNS را روشن کنید", "Turn DNS on first for this test"))
        }
        out
    }
}
