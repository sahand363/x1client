package app.xo.ui

import app.xo.data.tl
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Info
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xo.data.Cfg
import app.xo.data.Geo
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import app.xo.data.Names
import app.xo.data.Ribbon
import app.xo.dns.DnsVpnService
import app.xo.dns.PrivateDns
import app.xo.dns.Saved
import app.xo.dns.TestItem
import app.xo.dns.Tests
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DnsScreen(vm: Vm) {
    val st by vm.store.state.collectAsState()
    val dns by DnsVpnService.status.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tests by remember { mutableStateOf<List<TestItem>?>(null) }
    var testIp by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var tcp by remember { mutableStateOf(Saved.prefs(ctx).getBoolean("tcp", false)) }
    var auto by remember { mutableStateOf(Saved.prefs(ctx).getBoolean("auto", false)) }
    var info by remember { mutableStateOf(false) }
    var pdns by remember { mutableStateOf(false) }

    LaunchedEffect(dns.on, dns.entry, dns.tcp) {
        vm.liveMs = Vm.TESTING; vm.place = null
        if (dns.on && dns.entry.isNotEmpty()) vm.place = Geo.lookup(dns.entry)
    }
    if (dns.on && dns.entry.isNotEmpty()) LiveLoop(dns.entry, dns.tcp, vm.liveTick, everyMs = 60_000) {
        vm.liveMs = Vm.TESTING
        vm.liveMs = withContext(Dispatchers.IO) { Tests.dnsRtt(dns.entry, dns.tcp) }
    }

    Column(Modifier.fillMaxSize()) {
        // 0.6.0: the DNS tools as one row of small buttons
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolChip(tl("تست اتصال", "Connection test"), busy = testing) {
                // 0.4.5: nothing selected: the fastest measured config, else the first one
                val s = vm.store.cfg(vm.store.state.value.selected)
                    ?: vm.autoPick(vpn = false)?.let { c -> vm.select(c); vm.toast(tl("انتخاب خودکار: «${c.name}»", "Auto select: “${c.name}”")); vm.store.cfg(c.id) }
                if (s == null) { vm.toast(tl("هنوز ساب یا کانفیگی اضافه نکرده‌اید", "You haven't added a sub or config yet")); return@ToolChip }
                testing = true
                scope.launch {
                    // test from the phone's own network, not through a WireGuard tunnel
                    if (vm.wg.status.value.upId.isNotEmpty()) { vm.wg.down(); vm.toast(tl("وایرگارد برای تست خاموش شد", "WireGuard turned off for the test")) }
                    val ip = vm.entryIp(s.second)
                    testIp = ip ?: ""
                    tests = if (ip == null) listOf(TestItem(tl("پیدا کردن آدرس", "Find address"), false, tl("آدرس ${s.second.host} پیدا نشد", "Address ${s.second.host} not found"))) else Tests.run(ctx, ip, s.second.key)
                    testing = false
                }
            }
            ToolChip("TCP", on = tcp) {
                tcp = !tcp; Saved.prefs(ctx).edit().putBoolean("tcp", tcp).apply()
                if (dns.on) vm.startDns(tcp, auto)
            }
            ToolChip(tl("انتخاب خودکار", "Auto select"), on = auto) {
                auto = !auto; Saved.prefs(ctx).edit().putBoolean("auto", auto).apply()
            }
            Spacer(Modifier.weight(1f))
            RowIcon(Icons.Filled.Info, tl("راهنما", "Help")) { info = true }
        }
        if (PrivateDns.blocks(ctx) && !PrivateDns.canWrite(ctx)) {
            Gap(4)
            Banner(tl("Private DNS گوشی روشن است و DNS را دور می‌زند؛ برای راه‌حل بزنید", "Phone's Private DNS is on and bypasses DNS; tap for a fix")) { pdns = true }
        }
        SubsArea(vm, vpn = false, selected = st.selected, onSelect = { vm.pickDns(it, tcp) }, modifier = Modifier.weight(1f))
    }

    if (info) XoDialog(tl("TCP و انتخاب خودکار", "TCP and auto select"), { info = false }, tl("فهمیدم", "Got it"), { info = false }, dismiss = "") {
        Text(tl("حالت TCP", "TCP mode"), color = Xo.Ink, fontWeight = FontWeight.Medium)
        Gap(4)
        Text(
            tl("پرسش‌های DNS معمولاً از راه UDP و پورت ۵۳ می‌روند. بعضی اپراتورها این پورت را می‌بندند یا جواب را با جواب خودشان عوض می‌کنند. ", "DNS queries usually go over UDP port 53. Some carriers block this port or replace the reply with their own. ") +
                tl("حالت TCP همان پرسش‌ها را از راه TCP به ورودی می‌فرستد که دستکاری‌اش سخت‌تر است. ", "TCP mode sends the same queries to the entry over TCP, which is harder to tamper with. ") +
                tl("خاموش هم باشد، X1 اگر چند بار پشت سر هم از UDP جوابی نگیرد خودش به TCP می‌رود. روشنش کنید وقتی سایت‌ها گاهی باز می‌شوند و گاهی نه، یا تست «DNS ورودی» خطا می‌دهد. TCP کمی کندتر است.", "Even when off, X1 switches to TCP by itself if it gets no UDP reply several times in a row. Turn it on when sites sometimes open and sometimes don't, or the “Entry DNS” test gives an error. TCP is a bit slower."),
            color = Xo.Soft, fontSize = 13.sp
        )
        Gap(12)
        Text(tl("انتخاب خودکار", "Auto select"), color = Xo.Ink, fontWeight = FontWeight.Medium)
        Gap(4)
        Text(
            tl("روشن باشد، با زدن دکمه‌ی اتصال X1 همه‌ی ورودی‌های همه‌ی ساب‌ها را پینگ DNS می‌گیرد و از سریع‌ترین شروع می‌کند؛ اولین ورودی‌ای که فعال شود و درست جواب بدهد وصل می‌شود. ", "When on, tapping connect makes X1 DNS-ping every entry of every sub and start from the fastest; the first entry that activates and answers correctly gets connected. ") +
                tl("دیگر لازم نیست کانفیگی انتخاب کنید.", "You no longer need to pick a config."),
            color = Xo.Soft, fontSize = 13.sp
        )
    }
    if (pdns) PrivateDnsDialog(ctx) { pdns = false }
    tests?.let { TestsDialog(it, testIp, ctx) { tests = null } }
}

/** 0.6.0: the DNS tab's connect bar: status, live ping and place; a tap measures again. */
@Composable
fun DnsBottom(vm: Vm) {
    val st by vm.store.state.collectAsState()
    val dns by DnsVpnService.status.collectAsState()
    val ctx = LocalContext.current
    val sel = vm.store.cfg(st.selected)
    val auto = Saved.prefs(ctx).getBoolean("auto", false)
    BottomBar(
        title = when {
            dns.on -> dns.cfgName
            dns.starting || vm.dnsBusy -> tl("در حال وصل شدن…", "Connecting…")
            else -> tl("متصل نیست", "Not connected")
        },
        detail = when {
            dns.on -> listOfNotNull(
                pingPart(vm.liveMs), vm.place?.let { "${it.flag} ${it.country}" },
                if (dns.until > 0) tl("فعال تا ${hm(dns.until)}", "Active until ${hm(dns.until)}") else null,
                tl("${dns.queries} پرسش", "${dns.queries} queries") + (if (dns.failed > 0) tl(" (${dns.failed} بی‌جواب)", " (${dns.failed} no reply)") else ""), if (dns.tcp) "TCP" else null,
            ).joinToString("  ·  ")
            dns.note.isNotEmpty() -> dns.note
            auto -> tl("خودکار: سریع‌ترین ورودی‌ای که جواب بدهد", "Auto: fastest entry that replies")
            sel != null -> sel.second.name + (vm.pings[sel.second.id]?.let { "  ·  " + pingPart(it) } ?: "")
            else -> tl("یک کانفیگ انتخاب کنید", "Choose a config")
        },
        on = dns.on, busy = dns.starting || vm.dnsBusy, bad = !dns.on && dns.note.isNotEmpty(),
        onTap = { if (dns.on) vm.liveTick++ else sel?.let { vm.pingOne(it.second, vpn = false) } },
        onToggle = {
            if (dns.on || dns.starting) vm.stopDns()
            else vm.startDns(Saved.prefs(ctx).getBoolean("tcp", false), Saved.prefs(ctx).getBoolean("auto", false))
        },
    )
}

private fun hm(t: Long) = SimpleDateFormat("HH:mm", Locale.US).format(Date(t))

@Composable
fun switchColors(accent: androidx.compose.ui.graphics.Color = LocalAccent.current.color) = SwitchDefaults.colors(
    checkedThumbColor = Xo.Bg, checkedTrackColor = accent, uncheckedThumbColor = Xo.Soft,
    uncheckedTrackColor = Xo.Card2, uncheckedBorderColor = Xo.Line,
)

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, busy: Boolean = false, onClick: () -> Unit) {
    val a = LocalAccent.current
    Box(
        modifier.clip(RoundedCornerShape(6.dp)).background(Xo.Card).border(1.dp, a.deep, RoundedCornerShape(6.dp))
            .clickable(enabled = !busy, onClick = onClick).padding(vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        if (busy) CircularProgressIndicator(color = a.color, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else Text(text, color = a.color, fontWeight = FontWeight.Medium, fontSize = 14.sp)
    }
}

@Composable
fun Empty(title: String, body: String) {
    XoCard {
        Column(Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Xo.Ink, fontWeight = FontWeight.Medium)
            Gap(6)
            Text(body, color = Xo.Soft, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PrivateDnsDialog(ctx: Context, close: () -> Unit) {
    XoDialog(tl("Private DNS گوشی روشن است", "Phone's Private DNS is on"), close, tl("باز کردن تنظیمات شبکه", "Open network settings"), {
        try { ctx.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) } catch (_: Exception) {}
        close()
    }, dismiss = tl("بستن", "Close")) {
        Text(
            tl("روی «${PrivateDns.host(ctx)}» تنظیم شده و DNS را دور می‌زند. یا از تنظیمات خاموشش کنید، یا یک بار این دستور adb را بزنید (با زدن کپی می‌شود) تا X1 خودش موقع روشن کردن خاموشش کند و بعد برگرداند:", "Set to “${PrivateDns.host(ctx)}” and bypasses DNS. Either turn it off in settings, or run this adb command once (tap to copy) so X1 turns it off itself when connecting and restores it afterwards:"),
            color = Xo.Soft, fontSize = 13.sp
        )
        Gap(8)
        Text(
            PrivateDns.ADB, color = LocalAccent.current.color, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Xo.Bg).clickable {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("adb", PrivateDns.ADB))
            }.padding(10.dp),
            style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
        )
    }
}

@Composable
fun AddRibbonDialog(vm: Vm, close: () -> Unit) {
    val ctx = LocalContext.current
    val hint = remember { Names.pick(vm.store.names()) }
    var name by remember { mutableStateOf("") }
    var sub by remember { mutableStateOf("") }
    XoDialog(tl("ساب تازه", "New sub"), close, tl("ساختن", "Create"), {
        val s = sub.trim()
        if (s.isNotEmpty() && !s.startsWith("http")) { vm.toast(tl("لینک ساب باید با http شروع شود", "Sub link must start with http")); return@XoDialog }
        val r = vm.store.addRibbon(name.ifBlank { hint }, s)
        vm.setSub(r.id)
        close()
        if (s.isNotEmpty()) vm.launch { vm.refresh(r.id) }
    }) {
        Field(name, { name = it }, tl("نام (اختیاری)", "Name (optional)"), hint)
        Gap(10)
        Field(sub, { sub = it }, tl("لینک ساب (اختیاری)", "Sub link (optional)"), "https://…/sub/…", ltr = true)
        if (sub.trim().startsWith("http://", ignoreCase = true)) {
            Gap(6)
            // 0.4.9 (issue #1, finding 6)
            Text(tl("این ساب بدون رمزنگاری (http) است: هر کسی سر راه (اپراتور، وای‌فای، مودم) می‌تواند همه‌ی کانفیگ‌ها و رمزهایش را ببیند. اگر پنل HTTPS دارد، از لینک https استفاده کنید.", "This sub is unencrypted (http): anyone along the way (carrier, Wi-Fi, modem) can see all its configs and passwords. If the panel has HTTPS, use the https link."), color = Xo.Bad, fontSize = 12.sp)
        }
        Gap(6)
        Text(tl("بدون لینک، یک ریبون خالی برای کانفیگ‌های دستی ساخته می‌شود.", "Without a link, an empty sub is created for manual configs."), color = Xo.Dim, fontSize = 12.sp)
        Gap(4)
        Text(tl("چسباندن از کلیپ‌بورد", "Paste from clipboard"), color = LocalAccent.current.color, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable {
            sub = clip(ctx).trim()
        }.padding(6.dp))
    }
}

fun clip(ctx: Context): String =
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""

@Composable
private fun TestsDialog(items: List<TestItem>, ip: String, ctx: Context, close: () -> Unit) {
    XoDialog(tl("نتیجه‌ی تست", "Test result"), close, tl("تست مرورگر", "Browser test"), {
        // the page itself loads by IP (always opens), then checks from inside the browser whether check.xray-one resolves to the entry
        val url = if (ip.isNotEmpty()) "http://$ip/xo-check" else "http://check.xray-one/"
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
    }, dismiss = tl("بستن", "Close")) {
        items.forEach { t ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape)
                        .background(when (t.ok) { true -> Xo.Good; false -> Xo.Bad; null -> Xo.Dim })
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(t.title, color = Xo.Ink, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    Text(t.detail, color = Xo.Soft, fontSize = 12.sp)
                }
            }
        }
        Gap(8)
        Text(
            tl("«تست مرورگر» صفحه‌ای از ورودی باز می‌کند که خودش می‌گوید مرورگرتان از DNS ورودی استفاده می‌کند یا نه، و اگر نه، چه چیزی را خاموش کنید (Secure DNS در کروم، DNS over HTTPS در فایرفاکس). این صفحه به پنل نسخه‌ی 0.21.1 به بعد نیاز دارد.", "“Browser test” opens a page from the entry that tells you whether your browser uses the entry DNS, and if not, what to turn off (Secure DNS in Chrome, DNS over HTTPS in Firefox). This page needs panel version 0.21.1 or later."),
            color = Xo.Dim, fontSize = 12.sp
        )
    }
}

@Composable
fun SmallBtn(text: String, color: androidx.compose.ui.graphics.Color = LocalAccent.current.color, onClick: () -> Unit) {
    Text(
        text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 5.dp)
    )
}

/**
 * 0.4.4: a config's ping chip you can tap to test just that one again. Never
 * tested yet ([ms] null): a faint "پینگ" in the same place does the same.
 */
@Composable
fun PingChip(ms: Int?, onTap: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = ms != app.xo.ui.Vm.TESTING, onClick = onTap)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (ms == null) Chip(tl("پینگ", "Ping"), Xo.Dim) else PingBadge(ms)
    }
}

/** Green when fast, gold when slow, red when no answer. */
@Composable
fun PingBadge(ms: Int) {
    when {
        ms == app.xo.ui.Vm.TESTING -> CircularProgressIndicator(color = Xo.Soft, strokeWidth = 1.5.dp, modifier = Modifier.size(14.dp))
        ms < 0 -> Chip(tl("بی‌پاسخ", "No reply"), Xo.Bad)
        else -> Chip("$ms ms", ltr = true, color = if (ms < 300) Xo.Good else if (ms < 800) Xo.Gold else Xo.Bad)
    }
}

/**
 * 0.5.0: a config link or a sub link to pass on: a QR code (when it is short
 * enough to scan), copy, the system share sheet; [onDelete] adds a delete button
 * (the long press on a config used to go straight to delete).
 */
@Composable
fun ShareDialog(vm: Vm, title: String, text: String, onDelete: (() -> Unit)? = null, close: () -> Unit) {
    val ctx = LocalContext.current
    XoDialog(title, close, tl("کپی", "Copy"), {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("X1", text))
        vm.toast(tl("کپی شد", "Copied")); close()
    }, dismiss = tl("بستن", "Close")) {
        if (text.length <= Qr.MAX) QrImage(text, Modifier.fillMaxWidth())
        else Text(tl("برای QR خیلی بلند است؛ کپی کنید.", "Too long for QR; copy it instead."), color = Xo.Soft, fontSize = 12.sp)
        Gap(8)
        Text(
            text.take(400) + if (text.length > 400) " …" else "", color = Xo.Dim, fontSize = 11.sp, maxLines = 4,
            style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
        )
        Gap(10)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onDelete != null) SmallBtn(tl("حذف", "Delete"), Xo.Bad) { onDelete() }
            Spacer(Modifier.width(8.dp))
            SmallBtn(tl("اشتراک…", "Share…")) {
                try {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), title))
                } catch (_: Exception) {}
            }
        }
    }
}
