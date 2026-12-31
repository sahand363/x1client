package app.xo.ui

import app.xo.data.tl
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xo.data.WgTun
import app.xo.wg.Wg
import kotlinx.coroutines.delay

@Composable
fun WgScreen(vm: Vm) {
    val st by vm.store.state.collectAsState()
    val ws by vm.wg.status.collectAsState()
    val ctx = LocalContext.current
    var paste by remember { mutableStateOf(false) }
    var fromSub by remember { mutableStateOf(false) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText()
            val name = (uri.lastPathSegment ?: "").substringAfterLast('/').substringBeforeLast(".conf")
            vm.addWg(name, text)
        } catch (e: Exception) {
            vm.toast(tl("فایل خوانده نشد", "Couldn't read file"))
        }
    }
    // 0.6.0: the top bar's + menu
    LaunchedEffect(vm.importReq) {
        when (vm.importReq) {
            "wgfile" -> try { pick.launch(arrayOf("*/*")) } catch (_: Exception) {}
            "wgpaste" -> paste = true
            "wgsub" -> fromSub = true
            else -> return@LaunchedEffect
        }
        vm.importReq = ""
    }

    LiveLoop(ws.upId, everyMs = 2000) { if (ws.upId.isNotEmpty()) vm.wg.poll() }
    LaunchedEffect(ws.upId) { vm.liveMs = Vm.TESTING; vm.place = null }
    if (ws.upId.isNotEmpty()) LiveLoop(ws.upId, vm.liveTick, everyMs = 60_000) {
        if (vm.liveMs == Vm.TESTING) delay(1500) // let the first handshake finish
        vm.liveMs = Vm.TESTING
        // through the tunnel: 1.1.1.1 answers from wherever the server is
        vm.liveMs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.xo.data.Pinger.tcp("1.1.1.1", 443) }
        if (vm.place == null) vm.place = app.xo.data.Geo.lookup()
    }

    // 0.6.0: the tunnels as a plain list (v2rayNG's rows); the connect button at the bottom turns on the marked one
    val marked = ws.upId.ifEmpty { vm.wgPick.takeIf { id -> st.tunnels.any { it.id == id } } ?: st.tunnels.firstOrNull()?.id ?: "" }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = BottomRoom)) {
        if (ws.note.isNotEmpty()) item { Banner(ws.note) }
        if (st.tunnels.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Gap(30)
                Text(tl("تونلی نیست", "No tunnels"), color = Xo.Ink, fontWeight = FontWeight.Medium)
                Gap(6)
                Text(
                    tl("فایل یا لینک وایرگارد را با + بالای صفحه اضافه کنید. اگر سابی که اضافه کرده‌اید کانفیگ وایرگارد داشته باشد، خودش اینجا می‌آید.", "Add a WireGuard file or link with + at the top of the screen. If a sub you've added has a WireGuard config, it shows up here automatically."),
                    color = Xo.Soft, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
        items(st.tunnels, key = { it.id }) { t ->
            TunnelRow(vm, t, marked = t.id == marked, up = ws.upId == t.id, rx = ws.rx, tx = ws.tx, hs = ws.handshake)
            RowDivider()
        }
    }

    if (paste) {
        var name by remember { mutableStateOf("") }
        var text by remember { mutableStateOf("") }
        XoDialog(tl("وایرگارد از متن", "WireGuard from text"), { paste = false }, tl("افزودن", "Add"), { if (vm.addWg(name, text)) paste = false }) {
            Field(name, { name = it }, tl("نام (اختیاری)", "Name (optional)"))
            Gap(8)
            Field(text, { text = it }, tl("متن فایل یا لینک wireguard://", "File text or a wireguard:// link"), "[Interface]…", lines = 5, ltr = true)
            Gap(4)
            Text(tl("چسباندن از کلیپ‌بورد", "Paste from clipboard"), color = LocalAccent.current.color, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { text = clip(ctx) }.padding(6.dp))
        }
    }
    if (fromSub) {
        val subs = st.ribbons.filter { it.sub.isNotBlank() }
        XoDialog(tl("از کدام ساب؟", "From which sub?"), { fromSub = false }, tl("بستن", "Close"), { fromSub = false }, dismiss = "") {
            if (subs.isEmpty()) Text(tl("هنوز هیچ سابی اضافه نکرده‌اید؛ اول در تب DNS یا VPN با + یک ساب بدهید.", "You haven't added any subs yet; first add a sub with + in the DNS or VPN tab."), color = Xo.Soft)
            subs.forEach { r ->
                Text(
                    r.name, color = Xo.Ink, fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable {
                        fromSub = false
                        vm.launch {
                            try {
                                val n = vm.store.importWg(r.id)
                                vm.toast(if (n == 0) (if (vm.store.wgCount(r.id) > 0) tl("تونل‌های این ساب به‌روز شدند", "This sub's tunnels were updated") else tl("این ساب کانفیگ وایرگارد ندارد", "This sub has no WireGuard configs")) else tl("$n تونل اضافه شد", "$n tunnels added"))
                            } catch (e: Exception) {
                                vm.toast(e.message ?: tl("دریافت نشد", "Couldn't fetch"))
                            }
                        }
                    }.background(Xo.Card2).padding(14.dp)
                )
                Gap(8)
            }
        }
    }
}

/** 0.6.0: the WireGuard tab's connect bar: the tunnel that is on (or will be), live ping and traffic. */
@Composable
fun WgBottom(vm: Vm) {
    val st by vm.store.state.collectAsState()
    val ws by vm.wg.status.collectAsState()
    val up = st.tunnels.firstOrNull { it.id == ws.upId }
    val pick = up ?: st.tunnels.firstOrNull { it.id == vm.wgPick } ?: st.tunnels.firstOrNull()
    BottomBar(
        title = when {
            up != null -> up.name
            ws.busy -> tl("در حال وصل شدن…", "Connecting…")
            else -> tl("متصل نیست", "Not connected")
        },
        detail = when {
            up != null -> listOfNotNull(
                pingPart(vm.liveMs), vm.place?.let { "${it.flag} ${it.country}" }, "↓${bytes(ws.rx)} ↑${bytes(ws.tx)}",
            ).joinToString("  ·  ")
            pick != null -> pick.name
            else -> tl("اول با + یک تونل اضافه کنید", "First add a tunnel with +")
        },
        on = up != null, busy = ws.busy,
        // 0.5.2: WireGuard has no ping until it is connected
        onTap = { if (up != null) vm.liveTick++ else vm.toast(tl("پینگ وایرگارد بعد از وصل شدن، از داخل خود تونل گرفته می‌شود", "After connecting, WireGuard ping is measured from inside the tunnel itself")) },
        onToggle = { if (up != null) vm.stopWg() else if (pick != null) vm.startWg(pick) else vm.toast(tl("اول با + یک تونل اضافه کنید", "First add a tunnel with +")) },
    )
}

@Composable
private fun TunnelRow(vm: Vm, t: WgTun, marked: Boolean, up: Boolean, rx: Long, tx: Long, hs: Long) {
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val endpoint = remember(t.conf) { app.xo.data.Links.wgEndpoint(t.conf) }
    // 0.4.9 (issue #1, finding 5): a file that is not a full tunnel, or has no DNS, leaks
    val leak = remember(t.conf) { app.xo.data.WgCheck.check(t.conf).warning() }
    val accent = LocalAccent.current.color
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .background(if (marked) accent.copy(alpha = 0.05f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable {
                vm.wgPick = t.id
                // like a config in the VPN tab: while another tunnel is on, a tap moves to this one
                val upId = vm.wg.status.value.upId
                if (upId.isNotEmpty() && upId != t.id) vm.startWg(t)
            }
    ) {
        SelBar(marked)
        Column(Modifier.weight(1f).padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.name, Modifier.weight(1f), color = Xo.Ink, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                // 0.5.2: no ping until connected; then WireGuard's own, through the tunnel
                if (up) PingText(vm.liveMs) { vm.pingTunnel(t) }
                Box {
                    RowIcon(Icons.Filled.MoreVert, tl("گزینه‌ها", "Options")) { menu = true }
                    DropdownMenu(menu, { menu = false }, containerColor = Xo.Card2) {
                        DropdownMenuItem({ Text(tl("تغییر نام", "Rename")) }, { menu = false; rename = true })
                        DropdownMenuItem({ Text(tl("دیدن فایل", "View file")) }, { menu = false; show = true })
                        DropdownMenuItem({ Text(tl("حذف", "Delete"), color = Xo.Bad) }, { menu = false; del = true })
                    }
                }
            }
            Text(endpoint, color = Xo.Soft, fontSize = 13.sp, maxLines = 1)
            if (leak != null) {
                Gap(6)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(leak, color = Xo.Bad, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    SmallBtn(tl("اصلاح", "Fix"), Xo.Bad) {
                        vm.store.setTunnelConf(t.id, app.xo.data.WgCheck.fix(t.conf))
                        vm.toast(if (up) tl("اصلاح شد؛ برای اثر، تونل را یک بار خاموش و روشن کنید", "Fixed; turn the tunnel off and on once for it to take effect") else tl("اصلاح شد: همه‌ی ترافیک و DNS از تونل می‌رود", "Fixed: all traffic and DNS go through the tunnel"))
                    }
                }
            }
            if (up) {
                Gap(6)
                val ago = if (hs > 0) ((System.currentTimeMillis() - hs) / 1000).coerceAtLeast(0) else -1
                Text(
                    "↓ ${bytes(rx)}   ↑ ${bytes(tx)}   ·   " + if (ago < 0) tl("در انتظار دست‌دادن…", "Waiting for handshake…") else tl("آخرین دست‌دادن ${ago} ثانیه پیش", "Last handshake ${ago} seconds ago"),
                    color = if (ago in 0..180) accent else Xo.Soft, fontSize = 12.sp
                )
            }
        }
    }
    if (rename) {
        var name by remember { mutableStateOf(t.name) }
        XoDialog(tl("نام تونل", "Tunnel name"), { rename = false }, tl("ذخیره", "Save"), { vm.store.renameTunnel(t.id, name); rename = false }) {
            Field(name, { name = it }, tl("نام", "Name"))
        }
    }
    if (show) {
        XoDialog(t.name, { show = false }, tl("کپی", "Copy"), {
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("wg", t.conf)); show = false
        }, dismiss = tl("بستن", "Close")) {
            Text(
                t.conf, color = Xo.Ink, fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Xo.Bg).horizontalScroll(rememberScrollState()).padding(12.dp)
            )
        }
    }
    if (del) XoDialog(tl("حذف «${t.name}»؟", "Delete “${t.name}”?"), { del = false }, tl("حذف", "Delete"), {
        if (up) vm.stopWg()
        vm.store.deleteTunnel(t.id); del = false
    }, danger = true) {}
}

/** Validates and adds a tunnel; accepts a .conf text or a wireguard:// link. */
fun Vm.addWg(name: String, text: String): Boolean {
    var conf = text.trim()
    var n = name
    if (conf.startsWith("wireguard://")) {
        val got = app.xo.data.Links.wgConf(conf) ?: run { toast(tl("لینک وایرگارد درست نیست", "WireGuard link isn't valid")); return false }
        if (n.isBlank()) n = got.first
        conf = got.second
    }
    val err = Wg.check(conf)
    if (err != null) { toast(tl("فایل وایرگارد درست نیست: $err", "Invalid WireGuard file: $err")); return false }
    store.addTunnel(n, conf)
    val leak = app.xo.data.WgCheck.check(conf).warning()
    toast(if (leak == null) tl("تونل اضافه شد", "Tunnel added") else tl("تونل اضافه شد. $leak (دکمه‌ی «اصلاح» روی کارت تونل)", "Tunnel added. $leak (“Fix” button on the tunnel card)"))
    return true
}
