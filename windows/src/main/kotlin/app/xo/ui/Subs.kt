package app.xo.ui

import app.xo.data.tl
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xo.data.Cfg
import app.xo.data.Ribbon
import app.xo.xray.XrayConfig
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/*
 * 0.6.0: the subscriptions the way v2rayNG shows them: one tab per sub (swipe
 * or tap), its configs as a plain full-width list under it, and the connect
 * button with its status bar at the bottom. Sizes follow v2rayNG's own
 * (MainGroupTab, MainServerPager, MainBottomBar): 30dp tabs in a bar inset
 * 12dp, rows with a 4dp selection bar in a 10dp gutter, 8/12dp padding, 6dp
 * gaps, a 1dp divider inset 12dp; a 56dp round button in a 60dp track.
 * Shared by the DNS and VPN tabs.
 */

/** What a sub's long press (or the ⋮ menu) opens. */
enum class RibbonDlg { EDIT, SHARE, DELETE, ADD_CFG }

/** Room the lists keep under them for the connect bar. */
val BottomRoom = 96.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SubsArea(vm: Vm, vpn: Boolean, selected: String, onSelect: (Cfg) -> Unit, modifier: Modifier = Modifier) {
    val st by vm.store.state.collectAsState()
    val ribbons = st.ribbons
    val scope = rememberCoroutineScope()
    var tabMenu by remember { mutableStateOf(-1) }
    var cfgShare by remember { mutableStateOf<Pair<Ribbon, Cfg>?>(null) }
    var cfgDel by remember { mutableStateOf<Pair<Ribbon, Cfg>?>(null) }

    ImportHandler(vm)
    RibbonDialogs(vm, vpn)

    if (ribbons.isEmpty()) {
        Column(modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Gap(40)
            Text(tl("هنوز سابی نیست", "No subs yet"), color = Xo.Ink, fontWeight = FontWeight.Medium)
            Gap(6)
            Text(
                tl("با + بالای صفحه یک ساب یا کانفیگ وارد کنید (از کلیپ‌بورد، QR یا دستی). ساب‌ها بین تب DNS و VPN مشترک‌اند.", "Add a sub or config with + at the top of the screen (from clipboard, QR or manually). Subs are shared between the DNS and VPN tabs."),
                color = Xo.Soft, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        return
    }

    // the tab in front: the one picked last, else the one holding the selected config
    val want = ribbons.indexOfFirst { it.id == vm.subTab }.takeIf { it >= 0 }
        ?: ribbons.indexOfFirst { r -> r.configs.any { it.id == selected } }.takeIf { it >= 0 } ?: 0
    val pager = rememberPagerState(initialPage = want) { ribbons.size }
    LaunchedEffect(want, ribbons.size) {
        if (!pager.isScrollInProgress && pager.settledPage != want) pager.scrollToPage(want)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { p ->
            vm.store.state.value.ribbons.getOrNull(p)?.let { if (vm.subTab != it.id) vm.setSub(it.id) }
        }
    }

    Column(modifier) {
        GroupTabBar(
            ribbons, pager.currentPage.coerceIn(0, ribbons.lastIndex),
            onClick = { i -> scope.launch { pager.animateScrollToPage(i) } },
            onLong = { i -> tabMenu = i },
        ) { i ->
            val r = ribbons.getOrNull(i)
            DropdownMenu(tabMenu == i && r != null, { tabMenu = -1 }, containerColor = Xo.Card2) {
                if (r == null) return@DropdownMenu
                DropdownMenuItem({ Text(tl("ویرایش (نام و لینک ساب)", "Edit (name and sub link)")) }, { tabMenu = -1; vm.ribbonDlg = r.id to RibbonDlg.EDIT })
                if (r.sub.isNotBlank()) DropdownMenuItem({ Text(tl("به‌روزرسانی ساب", "Update sub")) }, { tabMenu = -1; vm.launch { vm.refresh(r.id) } })
                DropdownMenuItem({ Text(tl("تست همه", "Test all")) }, { tabMenu = -1; vm.pingRibbon(r.id, vpn) })
                DropdownMenuItem({ Text(if (r.sub.isNotBlank()) tl("اشتراک‌گذاری ساب", "Share sub") else tl("اشتراک‌گذاری کانفیگ‌ها", "Share configs")) }, { tabMenu = -1; vm.ribbonDlg = r.id to RibbonDlg.SHARE })
                DropdownMenuItem({ Text(tl("افزودن کانفیگ دستی", "Add config manually")) }, { tabMenu = -1; vm.ribbonDlg = r.id to RibbonDlg.ADD_CFG })
                DropdownMenuItem({ Text(tl("حذف ساب", "Delete sub"), color = Xo.Bad) }, { tabMenu = -1; vm.ribbonDlg = r.id to RibbonDlg.DELETE })
            }
        }
        ribbons.getOrNull(pager.currentPage)?.let { RibbonInfo(vm, it, vpn, ribbons) }
        HorizontalPager(
            pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1,
            key = { p -> ribbons.getOrNull(p)?.id ?: "p$p" },
        ) { p ->
            val r = ribbons.getOrNull(p) ?: return@HorizontalPager
            ConfigList(vm, r, vpn, selected, onSelect, onShare = { c -> cfgShare = r to c }, onDelete = { c -> cfgDel = r to c })
        }
    }

    cfgShare?.let { (r, c) ->
        ShareDialog(vm, c.name, c.raw, onDelete = { cfgShare = null; cfgDel = r to c }) { cfgShare = null }
    }
    cfgDel?.let { (r, c) ->
        XoDialog(tl("حذف «${c.name}»؟", "Delete “${c.name}”?"), { cfgDel = null }, tl("حذف", "Delete"), { vm.store.deleteCfg(r.id, c.id); cfgDel = null }, danger = true) {
            Text(if (r.sub.isNotBlank()) tl("با به‌روزرسانی بعدی ساب دوباره برمی‌گردد.", "It comes back with the next sub update.") else tl("این کانفیگ از ریبون پاک می‌شود.", "This config will be removed from the sub."), color = Xo.Soft)
        }
    }
}

/**
 * v2rayNG's group tabs: while they all fit they share the bar equally, else
 * they keep their natural width and the bar scrolls. Long press: the sub's menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GroupTabBar(ribbons: List<Ribbon>, sel: Int, onClick: (Int) -> Unit, onLong: (Int) -> Unit, menu: @Composable (Int) -> Unit) {
    val a = LocalAccent.current.color
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(8.dp)).background(Xo.Card2).border(0.5.dp, Xo.Line, RoundedCornerShape(8.dp))
    ) {
        val pad = 3.dp
        val avail = constraints.maxWidth - with(androidx.compose.ui.platform.LocalDensity.current) { (pad * 2).roundToPx() }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(pad)) {
            EqualOrNatural(avail) {
                ribbons.forEachIndexed { i, r ->
                    val on = i == sel
                    Box {
                        Row(
                            Modifier.clip(RoundedCornerShape(6.dp)).background(if (on) a.copy(alpha = 0.14f) else Color.Transparent)
                                .combinedClickable(onClick = { onClick(i) }, onLongClick = { onLong(i) })
                                .onSecondaryClick { onLong(i) }
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                r.name, color = if (on) a else Xo.Soft, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            )
                            if (r.configs.isNotEmpty()) {
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    Modifier.defaultMinSize(16.dp, 16.dp).clip(RoundedCornerShape(4.dp))
                                        .background(if (on) a else Xo.Soft.copy(alpha = 0.45f)).padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text(r.configs.size.toString(), color = Xo.Bg, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1) }
                            }
                        }
                        menu(i)
                    }
                }
            }
        }
    }
}

@Composable
private fun EqualOrNatural(availablePx: Int, content: @Composable () -> Unit) {
    Layout(content = content) { ms, _ ->
        if (ms.isEmpty()) return@Layout layout(0, 0) {}
        val gap = 2.dp.roundToPx()
        val h = 30.dp.roundToPx()
        val n = ms.size
        val gaps = gap * (n - 1)
        val natural = ms.map { it.maxIntrinsicWidth(h) }
        val share = (availablePx - gaps) / n
        val widths = when {
            availablePx <= 0 -> natural
            natural.all { it <= share } -> List(n) { share }
            natural.sum() + gaps <= availablePx -> { val extra = (availablePx - gaps - natural.sum()) / n; natural.map { it + extra } }
            else -> natural
        }
        val ps = ms.mapIndexed { i, m -> m.measure(Constraints.fixed(widths[i], h)) }
        layout(widths.sum() + gaps, h) {
            var x = 0
            ps.forEach { p -> p.placeRelative(x, 0); x += p.width + gap }
        }
    }
}

/** The sub in front: its traffic and days left, and a warning or two. */
@Composable
private fun RibbonInfo(vm: Vm, r: Ribbon, vpn: Boolean, all: List<Ribbon>) {
    val a = LocalAccent.current.color
    val st by vm.store.state.collectAsState()
    val wgN = st.tunnels.count { it.ribbon == r.id }
    val http = r.sub.startsWith("http://", ignoreCase = true)
    val unblock = !vpn && r.entries.isNotEmpty()
    // 0.6.1: the strip has the same shape for every sub in the tabs (empty where this one has
    // nothing), so the config list starts at the same height whichever sub is in front
    val anyUsage = all.any { it.usage.known }
    val anyTop = all.any { x -> x.sub.startsWith("http://", ignoreCase = true) || (!vpn && x.entries.isNotEmpty()) || st.tunnels.any { it.ribbon == x.id } }
    if (!anyUsage && !anyTop) return
    val top: @Composable () -> Unit = {
        if (unblock) { Chip(tl("تحریم‌شکن", "Unblocker")); Spacer(Modifier.width(6.dp)) }
        // 0.4.9 (issue #1, finding 6): the sub's body (every config's credentials) travels in clear
        if (http) { Chip(tl("ساب بدون رمزنگاری", "Unencrypted sub"), Xo.Bad); Spacer(Modifier.width(6.dp)) }
        if (wgN > 0) Text(
            tl("$wgN تونل وایرگارد ←", "$wgN WireGuard tunnels →"), color = Xo.Violet, fontSize = 12.sp,
            modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { vm.tab = 2 }.padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) {
        if (anyUsage) UsageStrip(r.usage.takeIf { it.known }, a, chart = vm.usageChart, trailing = top)
        else Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) { Spacer(Modifier.weight(1f)); top() }
    }
}

@Composable
private fun ConfigList(vm: Vm, r: Ribbon, vpn: Boolean, selected: String, onSelect: (Cfg) -> Unit, onShare: (Cfg) -> Unit, onDelete: (Cfg) -> Unit) {
    val list = vm.displayConfigs(r, vpn)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomRoom)) {
        if (list.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (r.sub.isBlank()) {
                    Text(tl("این ریبون کانفیگی ندارد", "This sub has no configs"), color = Xo.Soft, fontSize = 13.sp)
                    Gap(10)
                    SmallBtn(tl("افزودن کانفیگ دستی", "Add config manually")) { vm.ribbonDlg = r.id to RibbonDlg.ADD_CFG }
                } else {
                    Text(tl("ساب هنوز دریافت نشده", "Sub not fetched yet"), color = Xo.Soft, fontSize = 13.sp)
                    Gap(10)
                    SmallBtn(tl("به‌روزرسانی ساب", "Update sub")) { vm.launch { vm.refresh(r.id) } }
                }
            }
        }
        items(list, key = { it.id }) { c ->
            ConfigRow(vm, r, c, c.id == selected, vpn, onSelect, onShare, onDelete)
            RowDivider()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConfigRow(vm: Vm, r: Ribbon, c: Cfg, sel: Boolean, vpn: Boolean, onSelect: (Cfg) -> Unit, onShare: (Cfg) -> Unit, onDelete: (Cfg) -> Unit) {
    val a = LocalAccent.current.color
    val why = if (vpn) remember(c.raw) { XrayConfig.problem(c.raw) } else null
    val usable = why == null
    val isEntry = !vpn && c.host in r.entries
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .background(if (sel) a.copy(alpha = 0.05f) else Color.Transparent)
            .combinedClickable(
                onClick = { if (usable) onSelect(c) else vm.toast(why ?: tl("این کانفیگ در VPN کار نمی‌کند", "This config doesn't work in VPN")) },
                onLongClick = { onShare(c) },
            )
            .onSecondaryClick { onShare(c) }
    ) {
        SelBar(sel)
        Column(Modifier.weight(1f).padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.name, Modifier.weight(1f), color = if (usable) Xo.Ink else Xo.Dim, fontSize = 15.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                RowIcon(Icons.Filled.Share, tl("اشتراک", "Share")) { onShare(c) }
                RowIcon(Icons.Filled.Delete, tl("حذف", "Delete")) { onDelete(c) }
            }
            Text(
                if (c.port > 0) "${c.host}:${c.port}" else c.host, color = Xo.Soft, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Gap(6)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.kind, color = a.copy(alpha = 0.85f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (isEntry) { Chip(tl("ورودی", "Entry"), a); Spacer(Modifier.width(6.dp)) }
                if (!usable) { Chip(tl("ناسازگار", "Incompatible"), Xo.Dim); Spacer(Modifier.width(6.dp)) }
                PingText(vm.pings[c.id]) { vm.pingOne(c, vpn) }
            }
        }
    }
}

/** v2rayNG's selection mark: a 4dp bar in a 10dp gutter at the row's start. */
@Composable
fun SelBar(on: Boolean, color: Color = LocalAccent.current.color) {
    Box(Modifier.width(10.dp).fillMaxHeight()) {
        if (on) Box(Modifier.padding(start = 6.dp, top = 10.dp, bottom = 10.dp).width(4.dp).fillMaxHeight().background(color))
    }
}

@Composable
fun RowDivider() = Box(Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(1.dp).background(Xo.Line.copy(alpha = 0.6f)))

@Composable
fun RowIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = Xo.Soft, modifier = Modifier.size(20.dp))
    }
}

/** A config's test result, as v2rayNG writes it; tap to test that one again. */
@Composable
fun PingText(ms: Int?, onTap: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(4.dp)).clickable(enabled = ms != Vm.TESTING, onClick = onTap)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            ms == null -> Text(tl("تست", "Test"), color = Xo.Dim, fontSize = 12.sp)
            ms == Vm.TESTING -> CircularProgressIndicator(color = Xo.Soft, strokeWidth = 1.5.dp, modifier = Modifier.size(12.dp))
            ms < 0 -> Text(tl("بی‌پاسخ", "No reply"), color = Xo.Bad, fontSize = 12.sp)
            else -> Text(
                "$ms ms", fontSize = 12.sp, color = if (ms < 300) Xo.Good else if (ms < 800) Xo.Gold else Xo.Bad,
                style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
            )
        }
    }
}

/**
 * v2rayNG's connection bar: a rounded track with the status and, always on the
 * physical right, the round connect button. A tap on the track tests the line.
 */
@Composable
fun BottomBar(title: String, detail: String, on: Boolean, busy: Boolean, bad: Boolean = false, onTap: () -> Unit, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val a = LocalAccent.current
    val knob = 56.dp
    val track = 60.dp
    val inset = (track - knob) / 2
    val dir = LocalLayoutDirection.current
    Box(modifier.widthIn(max = 480.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.fillMaxWidth().height(track)) {
                Box(
                    Modifier.matchParentSize().clip(CircleShape).background(Xo.Card2)
                        .border(0.5.dp, if (on) a.color.copy(alpha = 0.45f) else Xo.Line, CircleShape).clickable(onClick = onTap)
                )
                CompositionLocalProvider(LocalLayoutDirection provides dir) {
                    Column(
                        Modifier.align(Alignment.CenterStart).fillMaxWidth().absolutePadding(left = 20.dp, right = knob + inset + 10.dp),
                    ) {
                        Text(title, color = Xo.Ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        if (detail.isNotEmpty()) Text(detail, color = if (bad) Xo.Bad else Xo.Soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Box(
                    Modifier.align(Alignment.CenterEnd).padding(end = inset).size(knob).clip(CircleShape)
                        .background(if (on) a.color else Xo.Line)
                        .clickable(enabled = !busy, onClick = onToggle),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        busy -> CircularProgressIndicator(color = if (on) Xo.Bg else a.color, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        on -> Box(Modifier.size(16.dp).clip(RoundedCornerShape(2.dp)).background(Xo.Bg))
                        else -> Icon(Icons.Filled.PlayArrow, tl("وصل", "Connected"), tint = Xo.Ink, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}

/** The dialogs a sub's menu opens (edit, share, delete, add a config by hand). */
@Composable
private fun RibbonDialogs(vm: Vm, vpn: Boolean) {
    val (id, what) = vm.ribbonDlg ?: return
    val st by vm.store.state.collectAsState()
    val r = st.ribbons.firstOrNull { it.id == id } ?: run { vm.ribbonDlg = null; return }
    val close = { vm.ribbonDlg = null }
    val clipboard = LocalClipboardManager.current
    when (what) {
        RibbonDlg.EDIT -> {
            // 0.5.0: the sub link can be changed too (a new link from the panel replaces the old one)
            var name by remember(id) { mutableStateOf(r.name) }
            var link by remember(id) { mutableStateOf(r.sub) }
            XoDialog(tl("ویرایش ساب", "Edit sub"), close, tl("ذخیره", "Save"), {
                val l = link.trim()
                if (l.isNotEmpty() && !l.startsWith("http")) { vm.toast(tl("لینک ساب باید با http شروع شود", "Sub link must start with http")); return@XoDialog }
                if (vm.store.editRibbon(r.id, name, l)) vm.launch { vm.refresh(r.id) }
                close()
            }) {
                Field(name, { name = it }, tl("نام", "Name"), tl("خالی بماند: یک شماره", "Leave empty: a number"))
                Gap(10)
                Field(link, { link = it }, tl("لینک ساب", "Sub link"), "https://…/sub/…", ltr = true)
                if (link.trim().startsWith("http://", ignoreCase = true)) {
                    Gap(6)
                    Text(tl("این ساب بدون رمزنگاری (http) است؛ اگر پنل HTTPS دارد، از لینک https استفاده کنید.", "This sub is unencrypted (http); if the panel has HTTPS, use the https link."), color = Xo.Bad, fontSize = 12.sp)
                }
                Gap(4)
                Text(tl("چسباندن از کلیپ‌بورد", "Paste from clipboard"), color = LocalAccent.current.color, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable {
                    link = clipboard.getText()?.text?.trim() ?: ""
                }.padding(6.dp))
                Gap(4)
                Text(
                    if (r.sub.isBlank()) tl("با گذاشتن لینک، این ریبون دستی به ساب تبدیل می‌شود و کانفیگ‌های ساب جای کانفیگ‌های فعلی را می‌گیرند.", "Adding a link turns this manual sub into a subscription, and the sub's configs replace the current configs.")
                    else tl("با لینک تازه، ساب همان لحظه دریافت می‌شود و کانفیگ‌هایش جای قبلی‌ها را می‌گیرند. خالی کردن لینک، ریبون را دستی می‌کند و کانفیگ‌ها می‌مانند.", "With a new link, the sub is fetched right away and its configs replace the previous ones. Clearing the link makes the sub manual and the configs stay."),
                    color = Xo.Dim, fontSize = 12.sp
                )
            }
        }
        RibbonDlg.SHARE -> {
            val text = if (r.sub.isNotBlank()) r.sub else r.configs.joinToString("\n") { it.raw }
            if (text.isBlank()) { close(); vm.toast(tl("این ریبون کانفیگی ندارد", "This sub has no configs")) } else ShareDialog(vm, r.name, text) { close() }
        }
        RibbonDlg.DELETE -> XoDialog(tl("حذف «${r.name}»؟", "Delete “${r.name}”?"), close, tl("حذف", "Delete"), { vm.store.deleteRibbon(r.id); close() }, danger = true) {
            Text(tl("کانفیگ‌های این ساب هم پاک می‌شوند.", "This sub's configs will be deleted too."), color = Xo.Soft)
        }
        RibbonDlg.ADD_CFG -> {
            var text by remember(id) { mutableStateOf("") }
            XoDialog(tl("کانفیگ دستی", "Manual config"), close, tl("افزودن", "Add"), { if (vm.importText(text, r.id)) close() }) {
                Field(text, { text = it }, tl("لینک‌ها، هر خط یکی", "Links, one per line"), "vless://…", lines = 4, ltr = true)
                Gap(4)
                Text(tl("چسباندن از کلیپ‌بورد", "Paste from clipboard"), color = LocalAccent.current.color, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable {
                    text = clipboard.getText()?.text ?: ""
                }.padding(6.dp))
                Gap(4)
                Text(
                    if (vpn) tl("کانفیگ‌ها در هر دو تب DNS و VPN دیده می‌شوند.", "Configs are shown in both the DNS and VPN tabs.") else tl("آدرس سرور کانفیگ، آدرس DNS می‌شود و با رمز خود کانفیگ فعال می‌شود.", "The config's server address becomes the DNS address and is activated with the config's own password."),
                    color = Xo.Dim, fontSize = 12.sp
                )
            }
        }
    }
}

/**
 * The + menu of the DNS and VPN tabs (v2rayNG's import menu): clipboard,
 * a QR picture, a file, a new sub, configs typed by hand.
 */
@Composable
fun ImportMenuItems(vm: Vm, close: () -> Unit) {
    DropdownMenuItem({ Text(tl("وارد کردن از کلیپ‌بورد", "Import from clipboard")) }, { close(); vm.importReq = "clip" })
    DropdownMenuItem({ Text(tl("وارد کردن از تصویر QR", "Import from QR image")) }, { close(); vm.importReq = "qr" })
    DropdownMenuItem({ Text(tl("وارد کردن از فایل", "Import from file")) }, { close(); vm.importReq = "file" })
    DropdownMenuItem({ Text(tl("افزودن ساب", "Add sub")) }, { close(); vm.importReq = "sub" })
    DropdownMenuItem({ Text(tl("افزودن کانفیگ دستی", "Add config manually")) }, { close(); vm.importReq = "manual" })
}

/** The ⋮ menu of the DNS and VPN tabs (v2rayNG's): acts on the sub in front. */
@Composable
fun MoreMenuItems(vm: Vm, vpn: Boolean, close: () -> Unit, extra: @Composable () -> Unit = {}) {
    val clipboard = LocalClipboardManager.current
    val r = vm.currentRibbon()
    if (r != null) {
        DropdownMenuItem({ Text(tl("تست همه", "Test all")) }, { close(); vm.pingRibbon(r.id, vpn) })
        DropdownMenuItem({ Text((if (vm.sortByPing) "✓  " else "") + tl("مرتب‌سازی بر اساس پینگ", "Sort by ping")) }, { close(); vm.changeSortByPing(!vm.sortByPing) })
        if (r.sub.isNotBlank()) DropdownMenuItem({ Text(tl("به‌روزرسانی این ساب", "Update this sub")) }, { close(); vm.launch { vm.refresh(r.id) } })
    }
    if (vm.store.state.value.ribbons.any { it.sub.isNotBlank() }) DropdownMenuItem({ Text(tl("به‌روزرسانی همه‌ی ساب‌ها", "Update all subs")) }, {
        close(); vm.store.state.value.ribbons.filter { it.sub.isNotBlank() }.forEach { s -> vm.launch { vm.refresh(s.id) } }
    })
    if (r != null) {
        DropdownMenuItem({ Text(tl("حذف کانفیگ‌های تکراری", "Delete duplicate configs")) }, {
            close(); val n = vm.store.dedupe(r.id); vm.toast(if (n == 0) tl("تکراری نبود", "No duplicates") else tl("$n کانفیگ تکراری پاک شد", "$n duplicate configs removed"))
        })
        DropdownMenuItem({ Text(tl("حذف کانفیگ‌های بی‌پاسخ (اول تست کنید)", "Delete no-reply configs (test first)")) }, {
            close()
            val tab = if (vpn) 1 else 0
            val dead = r.configs.filter { (vm.pings[it.id] ?: 0) < 0 && vm.pingTab[it.id] == tab }.map { it.id }.toSet()
            if (dead.isEmpty()) vm.toast(tl("کانفیگ بی‌پاسخی نیست؛ اول «تست همه» را بزنید", "No configs with no reply; tap “Test all” first"))
            else { vm.store.deleteCfgs(r.id, dead); vm.toast(tl("${dead.size} کانفیگ بی‌پاسخ پاک شد", "${dead.size} no-reply configs removed")) }
        })
        DropdownMenuItem({ Text(tl("کپی همه‌ی کانفیگ‌ها", "Copy all configs")) }, {
            close()
            if (r.configs.isEmpty()) vm.toast(tl("این ساب کانفیگی ندارد", "This sub has no configs"))
            else { clipboard.setText(AnnotatedString(r.configs.joinToString("\n") { it.raw })); vm.toast(tl("${r.configs.size} کانفیگ کپی شد", "${r.configs.size} configs copied")) }
        })
        DropdownMenuItem({ Text(tl("ویرایش ساب", "Edit sub")) }, { close(); vm.ribbonDlg = r.id to RibbonDlg.EDIT })
        DropdownMenuItem({ Text(tl("حذف ساب", "Delete sub"), color = Xo.Bad) }, { close(); vm.ribbonDlg = r.id to RibbonDlg.DELETE })
    }
    extra()
}

/** Carries out the + menu's choice (the pickers need to live in the screen). */
@Composable
private fun ImportHandler(vm: Vm) {
    val clipboard = LocalClipboardManager.current
    val pickQr = rememberPicker(image = true) { bytes, _ ->
        val text = decodeQrImage(bytes)
        if (text == null) vm.toast(tl("کد QR در این تصویر پیدا نشد", "No QR code found in this image")) else vm.importText(text)
    }
    val pickFile = rememberPicker(image = false) { bytes, name ->
        val text = bytes.toString(Charsets.UTF_8)
        if (text.contains("[Interface]")) vm.addWg(name.substringBeforeLast('.'), text) else vm.importText(text)
    }
    var manual by remember { mutableStateOf(false) }
    var addSub by remember { mutableStateOf(false) }
    LaunchedEffect(vm.importReq) {
        when (vm.importReq) {
            "clip" -> vm.importText(clipboard.getText()?.text ?: "")
            "qr" -> pickQr()
            "file" -> pickFile()
            "sub" -> addSub = true
            "manual" -> manual = true
        }
        vm.importReq = ""
    }
    if (addSub) AddRibbonDialog(vm) { addSub = false }
    if (manual) {
        var text by remember { mutableStateOf("") }
        XoDialog(tl("کانفیگ دستی", "Manual config"), { manual = false }, tl("افزودن", "Add"), { if (vm.importText(text)) manual = false }) {
            Field(text, { text = it }, tl("لینک‌ها یا لینک ساب، هر خط یکی", "Links or a sub link, one per line"), "vless://…", lines = 4, ltr = true)
            Gap(4)
            Text(tl("چسباندن از کلیپ‌بورد", "Paste from clipboard"), color = LocalAccent.current.color, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable {
                text = clipboard.getText()?.text ?: ""
            }.padding(6.dp))
            Gap(4)
            Text(tl("لینک کانفیگ‌ها به ساب دستیِ جلوی صفحه (یا یک ساب دستی تازه) می‌رود؛ لینک http ساب، ساب تازه می‌سازد.", "Config links go to the manual sub in front (or a new manual sub); an http sub link creates a new sub."), color = Xo.Dim, fontSize = 12.sp)
        }
    }
}
