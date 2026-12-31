package app.xo.ui

import app.xo.win.Prefs
import app.xo.data.Lang
import app.xo.data.tl
import app.xo.data.Split
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xo.win.Paths
import app.xo.win.Version
import app.xo.win.XrayWin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Settings, opened from the gear in the top bar: a sheet that slides up from the bottom, as on Android. */
@Composable
fun SettingsSheet(vm: Vm, onClose: () -> Unit) {
    var core by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { core = withContext(Dispatchers.IO) { XrayWin.version() } }
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    Box(
        Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(shown, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)).background(Xo.Card)
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 18.dp)
            ) {
                // the drag handle of a bottom sheet
                Box(Modifier.align(Alignment.CenterHorizontally).size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(6.dp)).background(Xo.Line))
                Gap(14)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tl("تنظیمات", "Settings"), fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Xo.Ink, modifier = Modifier.weight(1f))
                    // a clear way back: the backdrop is often hidden when the sheet fills the window
                    Box(
                        Modifier.clip(RoundedCornerShape(6.dp)).background(Xo.Card2).border(1.dp, Xo.Line, RoundedCornerShape(6.dp))
                            .clickable(onClick = onClose).padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(tl("✕  بستن", "✕  Close"), color = Xo.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                }
                Gap(16)
            // 0.6.0: the language, first thing in settings; the label is in both languages so either reader finds it
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Xo.Card2)
                    .border(1.dp, Xo.Line, RoundedCornerShape(6.dp)).padding(12.dp)
            ) {
                Text("Language  ·  زبان", fontWeight = FontWeight.Bold, color = Xo.Ink)
                Gap(8)
                Row(Modifier.fillMaxWidth()) {
                    Pill("English", Lang.en, Modifier.weight(1f)) { Lang.en = true; Prefs.app.putString("lang", "en") }
                    Spacer(Modifier.width(8.dp))
                    Pill("فارسی", !Lang.en, Modifier.weight(1f)) { Lang.en = false; Prefs.app.putString("lang", "fa") }
                }
            }
            Gap(16)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Xo.Card2)
                        .border(1.dp, if (vm.iranDirect) Xo.Teal.copy(alpha = 0.45f) else Xo.Line, RoundedCornerShape(6.dp))
                        .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tl("سایت‌های ایرانی بدون VPN", "Iranian sites without VPN"), color = Xo.Ink, fontWeight = FontWeight.Medium, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Switch(vm.iranDirect, { vm.changeIranDirect(it) }, colors = switchColors(Xo.Teal))
                    }
                    Gap(4)
                    Text(
                        if (vm.iranDirect)
                            tl("روشن: هر چه سرورش در ایران است (بر اساس آی‌پی، geoip:ir) و شبکه‌ی داخلی مستقیم باز می‌شود؛ بقیه از VPN. پسوند .ir ملاک نیست: سایت .ir که پشت Cloudflare یا روی سرور خارج است از VPN می‌رود. بانک‌ها و سایت‌های دولتی که با آی‌پی خارج باز نمی‌شوند هم کار می‌کنند و حجم سرور کمتر مصرف می‌شود.", "On: anything whose server is in Iran (by IP, geoip:ir) and the local network opens directly; the rest through VPN. The .ir suffix isn't the criterion: a .ir site behind Cloudflare or on a foreign server goes through VPN. Banks and government sites that don't open with a foreign IP also work, and less server data is used.")
                        else tl("خاموش: همه چیز جز شبکه‌ی داخلی (و فهرست «همیشه مستقیم») از VPN می‌رود.", "Off: everything except the local network (and the “Always direct” list) goes through VPN."),
                        color = Xo.Soft, fontSize = 12.sp
                    )
                    Gap(4)
                    Text(tl("فقط روی تب VPN اثر دارد؛ اگر وصل باشید، VPN با تنظیم تازه دوباره وصل می‌شود.", "Only affects the VPN tab; if you're connected, the VPN reconnects with the new setting."), color = Xo.Dim, fontSize = 11.sp)
                }
                Gap(10)
                ToggleCard(tl("کیل‌سوییچ", "Kill switch"), vm.killSwitch, { vm.changeKillSwitch(it) },
                    if (vm.killSwitch) tl("روشن: وقتی VPN وصل است، هیچ برنامه‌ای جز از راه VPN (و شبکه‌ی داخلی) به اینترنت نمی‌رسد، DNS و IPv6 هم؛ از هر کارت شبکه‌ای (وای‌فای، کابل، USB، آداپتور برنامه‌های دیگر). موقع جابه‌جایی کانفیگ، اتصال دوباره، قطع شدن ناگهانی Xray یا خود X1، خواب ویندوز و عوض شدن شبکه هم بسته می‌ماند. فقط با خاموش کردن VPN (یا راه‌اندازی دوباره‌ی ویندوز) برداشته می‌شود.", "On: while VPN is connected, no app reaches the internet except through VPN (and the local network), DNS and IPv6 included; from any network adapter (Wi-Fi, cable, USB, other apps' adapters). It also stays blocked while switching configs, reconnecting, if Xray or X1 itself suddenly closes, during Windows sleep and network changes. It's only removed by turning off VPN (or restarting Windows).")
                    else tl("خاموش: اگر Xray ناگهان بسته شود، تا وقتی دوباره وصل شود ترافیک از اینترنت خودتان می‌رود.", "Off: if Xray suddenly closes, traffic goes over your own internet until it reconnects."))
                Gap(10)
                ToggleCard(tl("مرتب‌سازی کانفیگ‌ها بر اساس پینگ", "Sort configs by ping"), vm.sortByPing, { vm.changeSortByPing(it) },
                    if (vm.sortByPing)
                        tl("روشن: در هر ریبون، کانفیگ‌ها بر اساس آخرین پینگِ همین تب مرتب می‌شوند: کمترین پینگ بالا و کانفیگ‌هایی که جواب نداده‌اند آخر فهرست. مرتب‌سازی وقتی اعمال می‌شود که پینگ‌گرفتن تمام شده باشد، تا فهرست زیر دستتان نپرد.", "On: in each sub, configs are sorted by this tab's latest ping: lowest ping on top, and configs that didn't reply at the end. Sorting applies once pinging is done, so the list doesn't jump under your finger.")
                    else tl("خاموش: کانفیگ‌ها با همان ترتیب خود ساب نشان داده می‌شوند.", "Off: configs are shown in the sub's own order."))
                Gap(10)
                ToggleCard(tl("چارت مصرف هفتگی ساب‌ها", "Weekly sub usage chart"), vm.usageChart, { vm.changeUsageChart(it) },
                    if (vm.usageChart) tl("روشن: زیر نام هر ساب، مصرف ۷ روز اخیر به‌صورت ستون‌های کوچک (دانلود بنفش، آپلود طلایی روی آن). امروز سمت چپ است.", "On: under each sub's name, the last 7 days of usage as small bars (download purple, upload gold on top). Today is on the left.") else tl("خاموش: فقط حجم مصرفی و روزهای مانده نشان داده می‌شود.", "Off: only data used and days left are shown."))
                Gap(10)
                AutoPingCard(vm)
                Gap(10)
                LearnedSites(vm)
                Gap(10)
                Overrides(vm)
            Gap(14)
            SplitCard(vm, windows = true)
                Gap(10)
                ToggleCard(tl("بستن QUIC (UDP 443)", "Block QUIC (UDP 443)"), vm.blockQuic, { vm.changeBlockQuic(it) },
                    tl("روشن: یوتیوب و مرورگرها به جای QUIC از TCP می‌روند که از راه تونل معمولاً خیلی سریع‌تر و پایدارتر است. سایت‌های ایرانی مستقیم اثری نمی‌گیرند.", "On: YouTube and browsers use TCP instead of QUIC, which is usually much faster and more stable through the tunnel. Direct Iranian sites aren't affected."))
                Gap(12)
                Text(
                    tl("DNS: ویندوز مستقیم از ورودی می‌پرسد (DNS کارت‌های شبکه و یک قانون NRPT) و موقع خاموش کردن یا بستن X1 همه چیز برمی‌گردد؛ اگر X1 ناگهان بسته شود، دفعه‌ی بعد یا با روشن شدن دوباره‌ی ویندوز برمی‌گردد.", "DNS: Windows asks the entry directly (network adapter DNS and an NRPT rule), and everything is restored when X1 is turned off or closed; if X1 closes suddenly, it is restored next time or when Windows restarts."),
                    color = Xo.Dim, fontSize = 11.sp
                )
                Gap(12)
                UpdateCard(vm)
                Gap(18)
                Text(
                    "X1 ${Version.NAME} · Windows" + (if (core.isNotEmpty()) "  ·  $core" else "") + (if (!vm.admin && Paths.isWindows) "  ·  no admin" else ""),
                    color = Xo.Dim, fontSize = 11.sp,
                    style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** One setting with a switch and its explanation, like the Iranian-sites card. */
@Composable
private fun ToggleCard(title: String, on: Boolean, onChange: (Boolean) -> Unit, desc: String) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Xo.Card2)
            .border(1.dp, if (on) Xo.Teal.copy(alpha = 0.45f) else Xo.Line, RoundedCornerShape(6.dp))
            .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Xo.Ink, fontWeight = FontWeight.Medium, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Switch(on, onChange, colors = switchColors(Xo.Teal))
        }
        Gap(2)
        Text(desc, color = Xo.Soft, fontSize = 12.sp)
    }
}

/** «همیشه از VPN» / «همیشه مستقیم»: one domain or IP/CIDR per line, saved in the Store (Android 0.4.3). */
@Composable
private fun Overrides(vm: Vm) {
    val st by vm.store.state.collectAsState()
    var vpn by remember(st.alwaysVpn) { mutableStateOf(st.alwaysVpn) }
    var direct by remember(st.alwaysDirect) { mutableStateOf(st.alwaysDirect) }
    val changed = vpn.trim() != st.alwaysVpn || direct.trim() != st.alwaysDirect
    val bad = remember(vpn, direct) { app.xo.xray.XrayConfig.parseList(vpn).bad + app.xo.xray.XrayConfig.parseList(direct).bad }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Xo.Card2)
            .border(1.dp, if (changed) Xo.Gold.copy(alpha = 0.5f) else Xo.Line, RoundedCornerShape(6.dp))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)
    ) {
        Text(tl("استثناها", "Exceptions"), color = Xo.Ink, fontWeight = FontWeight.Medium, fontSize = 15.sp)
        Gap(4)
        Text(
            tl("هر خط یک دامنه (زیردامنه‌هایش هم) یا آی‌پی/CIDR. «همیشه از VPN» بر همه چیز مقدم است؛ مثلاً پنل .ir خودتان که سرورش خارج است.", "One domain (and its subdomains) or IP/CIDR per line. “Always VPN” takes priority over everything; e.g. your own .ir panel whose server is abroad."),
            color = Xo.Soft, fontSize = 12.sp
        )
        Gap(10)
        Field(vpn, { vpn = it }, tl("همیشه از VPN", "Always VPN"), "panel.example.ir\n203.0.113.0/24", lines = 3, ltr = true)
        Gap(8)
        Field(direct, { direct = it }, tl("همیشه مستقیم", "Always direct"), "example.com\n192.0.2.10", lines = 3, ltr = true)
        if (bad.isNotEmpty()) {
            Gap(6)
            Text(
                tl("این خط‌ها شناخته نشد و نادیده گرفته می‌شود: ", "These lines weren't recognized and will be ignored: ") + bad.take(3).joinToString(tl("، ", ", ")) + if (bad.size > 3) " …" else "",
                color = Xo.Bad, fontSize = 11.sp
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tl("فقط روی تب VPN اثر دارد.", "Only affects the VPN tab."), color = Xo.Dim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.changeOverrides(vpn.trim(), direct.trim()) }, enabled = changed) {
                Text(tl("ذخیره", "Save"), color = if (changed) Xo.Gold else Xo.Dim, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** «یادگیری خودکار» and how many Iranian sites were learned, with a button to forget them (Android 0.4.4). */
@Composable
private fun LearnedSites(vm: Vm) {
    val st by vm.store.state.collectAsState()
    var ask by remember { mutableStateOf(false) }
    val n = st.learnedIr.size
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Xo.Card2)
            .border(1.dp, if (st.learnIr) Xo.Teal.copy(alpha = 0.45f) else Xo.Line, RoundedCornerShape(6.dp))
            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tl("یادگیری خودکار سایت‌های ایرانی", "Auto learning of Iranian sites"), color = Xo.Ink, fontWeight = FontWeight.Medium, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Switch(st.learnIr, { vm.changeLearnIr(it) }, colors = switchColors(Xo.Teal))
        }
        Gap(4)
        Text(
            tl("سایتی که از داخل تونل جوابش آی‌پی ایران است یاد گرفته می‌شود و از اتصال بعدی با DNS ایران باز می‌شود تا مستقیم برود. ", "A site whose answer from inside the tunnel is an Iranian IP gets learned, and from the next connection it's resolved with Iranian DNS so it goes direct. ") +
                tl("هیچ سایتی برای امتحان به DNS ایران فرستاده نمی‌شود و فهرست «همیشه از VPN» هرگز یاد گرفته نمی‌شود. هر سایت بعد از ۳۰ روز فراموش می‌شود.", "No site is sent to the Iran DNS for testing, and the “Always VPN” list is never learned. Each site is forgotten after 30 days.") +
                if (!st.learnIr) tl(" خاموش: چیزی یاد گرفته نمی‌شود و فهرست یادگرفته هم به کار نمی‌رود.", " Off: nothing is learned and the learned list is not used either.") else "",
            color = Xo.Soft, fontSize = 12.sp
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tl("سایت‌های ایرانیِ یادگرفته: $n", "Learned Iranian sites: $n"), color = Xo.Soft, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { ask = true }, enabled = n > 0) {
                Text(tl("پاک کردن", "Clear"), color = if (n > 0) Xo.Bad else Xo.Dim, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (ask) XoDialog(tl("پاک کردن سایت‌های یادگرفته؟", "Clear learned sites?"), { ask = false }, tl("پاک کردن", "Clear"), { ask = false; vm.clearLearned() }, danger = true) {
        Text(tl("$n سایت فراموش می‌شود و دوباره از داخل تونل یاد گرفته می‌شود.", "$n sites will be forgotten and learned again from inside the tunnel."), color = Xo.Soft, fontSize = 13.sp)
    }
}

/** 0.2.0 (Android 0.4.8): timed ping of the connected ribbon, moving to the fastest config. */
@Composable
private fun AutoPingCard(vm: Vm) {
    val on = vm.autoPingMin > 0
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Xo.Card2)
            .border(1.dp, if (on) Xo.Teal.copy(alpha = 0.45f) else Xo.Line, RoundedCornerShape(6.dp))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)
    ) {
        Text(tl("پینگ خودکار و رفتن روی سریع‌ترین", "Auto ping and switch to the fastest"), color = Xo.Ink, fontWeight = FontWeight.Medium, fontSize = 15.sp)
        Gap(8)
        Row(Modifier.fillMaxWidth()) {
            listOf(0 to tl("خاموش", "Off"), 2 to tl("۲ دقیقه", "2 minutes"), 5 to tl("۵ دقیقه", "5 minutes"), 10 to tl("۱۰ دقیقه", "10 minutes"), 20 to tl("۲۰ دقیقه", "20 minutes")).forEachIndexed { i, (m, label) ->
                if (i > 0) Spacer(Modifier.width(6.dp))
                Pill(label, vm.autoPingMin == m, Modifier.weight(1f)) { vm.changeAutoPing(m) }
            }
        }
        Gap(6)
        Text(
            if (on)
                tl("هر ${vm.autoPingMin} دقیقه، وقتی VPN وصل است، همه‌ی کانفیگ‌های همان ریبون پینگ می‌شوند، دوباره مرتب می‌شوند و اگر کانفیگی واضحاً سریع‌تر باشد (دست‌کم ۳۰ میلی‌ثانیه و ۲۰٪) یا کانفیگ فعلی جواب ندهد، بدون قطع شدن روی آن می‌رود. تا وقتی X1 باز است (یا در سینی کنار ساعت) کار می‌کند.", "Every ${vm.autoPingMin} minutes, while the VPN is connected, all configs in the same sub are pinged and re-sorted, and if a config is clearly faster (at least 30 ms and 20%) or the current config doesn't respond, it switches to it without disconnecting. Works as long as X1 is open (or in the tray by the clock).")
            else tl("خاموش: فقط وقتی خودتان «پینگ همه» را بزنید پینگ گرفته می‌شود.", "Off: ping runs only when you tap “Ping all” yourself."),
            color = Xo.Soft, fontSize = 12.sp
        )
        if (on) {
            Gap(10)
            Row(Modifier.fillMaxWidth()) {
                Pill(tl("فقط همان آی‌پی خروجی", "Only that same exit IP"), !vm.autoAnyIp, Modifier.weight(1f)) { vm.changeAutoAnyIp(false) }
                Spacer(Modifier.width(6.dp))
                Pill(tl("هر آی‌پی در همین ریبون", "Any IP in this sub"), vm.autoAnyIp, Modifier.weight(1f)) { vm.changeAutoAnyIp(true) }
            }
            Gap(6)
            Text(
                if (!vm.autoAnyIp)
                    tl("فقط بین کانفیگ‌هایی می‌چرخد که از همان آی‌پی خروجی بیرون می‌آیند (مثلاً کانفیگ وارپ یا سرور دیگر کنار گذاشته می‌شود). کانفیگی که آی‌پی‌اش هنوز معلوم نیست یک بار امتحان می‌شود و اگر آی‌پی دیگری داشت، همان لحظه برمی‌گردد.", "Only rotates between configs that exit from the same IP (e.g. a WARP config or another server is skipped). A config whose IP isn't known yet is tried once, and if it has a different IP, it switches back right away.")
                else tl("روی سریع‌ترین کانفیگ همین ریبون می‌رود، حتی اگر آی‌پی خروجی‌اش فرق کند.", "Goes to the fastest config in this sub, even if its exit IP differs."),
                color = Xo.Soft, fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, color = if (selected) Xo.Teal else Xo.Soft, fontSize = 11.sp, maxLines = 1,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(6.dp))
            .background(if (selected) Xo.Teal.copy(alpha = 0.14f) else Xo.Card)
            .border(1.dp, if (selected) Xo.Teal.copy(alpha = 0.6f) else Xo.Line, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick).padding(vertical = 7.dp)
    )
}

/** 0.2.1: "check for updates" and install the new version from this repo's GitHub releases. */
@Composable
private fun UpdateCard(vm: Vm) {
    val rel = vm.updateRel
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Xo.Card2)
            .border(1.dp, if (rel != null) Xo.Teal.copy(alpha = 0.45f) else Xo.Line, RoundedCornerShape(6.dp))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tl("به‌روزرسانی X1", "Update X1"), color = Xo.Ink, fontWeight = FontWeight.Medium, fontSize = 15.sp, modifier = Modifier.weight(1f))
            when {
                vm.updatePct >= 0 -> Text(tl("${vm.updatePct}٪", "${vm.updatePct}%"), color = Xo.Teal, fontSize = 13.sp)
                rel != null && vm.updateTwoWays -> Row(verticalAlignment = Alignment.CenterVertically) {
                    // 0.5.6: like v2rayN's "with proxy" / "without proxy"
                    SmallBtn(tl("نصب با VPN", "Install via VPN"), Xo.Teal) { vm.installUpdate(viaVpn = true) }
                    Spacer(Modifier.width(6.dp))
                    SmallBtn(tl("بدون VPN", "No VPN"), Xo.Soft) { vm.installUpdate(viaVpn = false) }
                }
                rel != null -> SmallBtn(tl("نصب ${rel.version}", "Install ${rel.version}"), Xo.Teal) { vm.installUpdate() }
                else -> SmallBtn(if (vm.updateBusy) "…" else tl("بررسی", "Check"), Xo.Teal) { if (!vm.updateBusy) vm.checkUpdate(silent = false) }
            }
        }
        if (vm.updateNote.isNotEmpty()) {
            Gap(4)
            Text(vm.updateNote, color = Xo.Soft, fontSize = 12.sp)
        }
        Gap(4)
        Text(tl("نسخه‌ی تازه (MSI) از صفحه‌ی Releases گیت‌هاب X1 دانلود و نصب می‌شود؛ X1 همه چیز را خاموش می‌کند و بسته می‌شود تا نصب‌کننده جایش را بگیرد. تنظیمات و ساب‌ها می‌مانند.", "The new version (MSI) is downloaded from the X1 GitHub Releases page and installed; X1 turns everything off and closes so the installer can replace it. Settings and subs are kept."), color = Xo.Dim, fontSize = 11.sp)
    }
}

/**
 * 0.5.7 / Windows 0.2.8: split tunnel by app. Edited here, applied with
 * «ذخیره» (a running tunnel reconnects). [windows]: programs are process
 * names (picked from the running ones or typed), and WireGuard cannot split.
 */
@Composable
private fun SplitCard(vm: Vm, windows: Boolean) {
    val st by vm.store.state.collectAsState()
    var mode by remember(st.split) { mutableStateOf(st.split.mode) }
    var apps by remember(st.split) { mutableStateOf(st.split.apps) }
    var picking by remember { mutableStateOf(false) }
    var labels by remember { mutableStateOf(emptyMap<String, String>()) }
    LaunchedEffect(Unit) { labels = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { vm.appList().toMap() } }
    val next = Split(mode, apps)
    val changed = next != st.split
    val on = mode != Split.Mode.OFF
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Xo.Card2)
            .border(1.dp, if (changed) Xo.Gold.copy(alpha = 0.5f) else if (st.split.active) Xo.Teal.copy(alpha = 0.45f) else Xo.Line, RoundedCornerShape(6.dp))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)
    ) {
        Text(tl("تونل جداگانه (Split tunnel)", "Split tunnel"), color = Xo.Ink, fontWeight = FontWeight.Medium, fontSize = 15.sp)
        Gap(8)
        Row(Modifier.fillMaxWidth()) {
            listOf(Split.Mode.OFF to tl("خاموش", "Off"), Split.Mode.ONLY to tl("فقط این برنامه‌ها", "Only these apps"), Split.Mode.EXCEPT to tl("همه جز این‌ها", "All except these"))
                .forEachIndexed { i, (m, label) ->
                    if (i > 0) Spacer(Modifier.width(6.dp))
                    Pill(label, mode == m, Modifier.weight(1f)) { mode = m }
                }
        }
        Gap(6)
        Text(
            when (mode) {
                Split.Mode.OFF -> tl("خاموش: همه‌ی برنامه‌ها از VPN می‌روند (با همان قاعده‌های سایت‌های ایرانی و استثناها).", "Off: all apps go through VPN (with the same Iranian sites rules and exceptions).")
                Split.Mode.ONLY -> tl("فقط برنامه‌های این فهرست از VPN می‌روند؛ بقیه مستقیم. سایت‌های ایرانی و «همیشه مستقیم» برای همین برنامه‌ها هم مستقیم می‌مانند.", "Only apps in this list go through VPN; the rest go direct. Iranian sites and “Always direct” stay direct for these apps too.")
                Split.Mode.EXCEPT -> tl("همه از VPN می‌روند جز برنامه‌های این فهرست، که کاملاً مستقیم‌اند.", "Everything goes through the VPN except the apps in this list, which are fully direct.")
            },
            color = Xo.Soft, fontSize = 12.sp
        )
        if (on) {
            Gap(8)
            apps.forEach { id ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(labels[id] ?: id, color = Xo.Ink, fontSize = 13.sp, maxLines = 1)
                        if (!windows && labels[id] != null) Text(id, color = Xo.Dim, fontSize = 10.sp, maxLines = 1)
                    }
                    Text("✕", color = Xo.Soft, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { apps = apps - id }.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            if (apps.isEmpty()) Text(tl("هنوز برنامه‌ای انتخاب نشده.", "No apps selected yet."), color = Xo.Dim, fontSize = 12.sp)
            Gap(6)
            SmallBtn(if (windows) tl("افزودن برنامه", "Add app") else tl("انتخاب برنامه‌ها", "Select apps"), Xo.Teal) { picking = true }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (windows) tl("روی VPN (Xray) اثر دارد؛ وایرگارد ویندوز تقسیم برنامه‌ای ندارد.", "Affects VPN (Xray); Windows WireGuard has no per-app split.") else tl("روی VPN و وایرگارد اثر دارد. X1 خودش همیشه بیرون VPN می‌ماند تا پینگ‌ها واقعی باشند.", "Affects VPN and WireGuard. X1 itself always stays outside VPN so pings are real."),
                color = Xo.Dim, fontSize = 11.sp, modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { vm.changeSplit(next) }, enabled = changed) {
                Text(tl("ذخیره", "Save"), color = if (changed) Xo.Gold else Xo.Dim, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (picking) {
        var q by remember { mutableStateOf("") }
        var typed by remember { mutableStateOf("") }
        var chosen by remember { mutableStateOf(apps.toSet()) }
        XoDialog(if (windows) tl("افزودن برنامه", "Add app") else tl("انتخاب برنامه‌ها", "Select apps"), { picking = false }, tl("تأیید", "OK"), {
            val extra = Split.winProcess(typed)
            apps = (apps.filter { it in chosen } + chosen.filter { it !in apps } + if (windows && extra.isNotEmpty()) listOf(extra) else emptyList()).distinct()
            picking = false
        }) {
            if (windows) {
                Field(typed, { typed = it }, tl("نام برنامه یا مسیر", "App name or path"), tl("chrome.exe  یا  C:/Games/", "chrome.exe  or  C:/Games/"), ltr = true)
                Gap(6)
                Text(tl("یا از برنامه‌های در حال اجرا:", "Or from running apps:"), color = Xo.Soft, fontSize = 12.sp)
                Gap(6)
            }
            Field(q, { q = it }, tl("جستجو", "Search"), ltr = false)
            Gap(6)
            val list = labels.entries.filter { q.isBlank() || it.value.contains(q.trim(), true) || it.key.contains(q.trim(), true) }
            Column(Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                if (list.isEmpty()) Text(tl("برنامه‌ای پیدا نشد", "No apps found"), color = Xo.Dim, fontSize = 12.sp)
                list.forEach { (id, label) ->
                    val sel = id in chosen
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { chosen = if (sel) chosen - id else chosen + id }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (sel) "☑" else "☐", color = if (sel) Xo.Teal else Xo.Soft, fontSize = 16.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = Xo.Ink, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
