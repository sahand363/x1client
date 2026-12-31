package app.xo.ui

import app.xo.data.tl
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xo.win.DnsMode
import app.xo.win.Elevation
import app.xo.win.Paths
import app.xo.win.Version
import app.xo.win.XrayWin

/**
 * The whole window, laid out like v2rayNG (0.3.0): a slim top bar (+, ⋮,
 * settings), the three modes as tabs, the subs as tabs over a full-width
 * list, and the connect button with its status bar at the bottom.
 */
@Composable
fun Root(vm: Vm, crash: String?, onExit: () -> Unit) {
    var crashText by remember { mutableStateOf(crash) }
    val snack = remember { SnackbarHostState() }
    vm.bindSnack(snack)
    Box(Modifier.fillMaxSize().background(Xo.Bg)) {
        Column(Modifier.widthIn(max = 620.dp).fillMaxSize().align(Alignment.TopCenter)) {
            TopBar(vm, Version.NAME, logo = {
                // the X1 mark (X and a 1 drawn as an arrow), same as the app icon
                Image(rememberVectorPainter(X1Icon.Mark), "X1", Modifier.size(36.dp))
            }, onExit = onExit, moreExtra = { close -> if (vm.tab == 1) ReportMenuItem(vm, close) })
            if (!vm.admin) AdminCard()
            val dns by DnsMode.status.collectAsState()
            val xs by XrayWin.status.collectAsState()
            val ws by vm.wg.status.collectAsState()
            XoTabBar(vm.tab, listOf(dns.on, xs.on, ws.upId.isNotEmpty())) { vm.tab = it }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                TabAccent(vm.tab) { when (vm.tab) { 0 -> DnsScreen(vm); 1 -> VpnScreen(vm); else -> WgScreen(vm) } }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).widthIn(max = 620.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            TabAccent(vm.tab) { when (vm.tab) { 0 -> DnsBottom(vm); 1 -> VpnBottom(vm); else -> WgBottom(vm) } }
        }
        if (vm.settingsOpen) TabAccent(vm.tab) { SettingsSheet(vm) { vm.settingsOpen = false } }
        crashText?.let { t -> CrashDialog(t) { crashText = null } }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).widthIn(max = 620.dp).padding(start = 16.dp, end = 16.dp, bottom = 88.dp)) {
            Snackbar(it, containerColor = Xo.Card2, contentColor = Xo.Ink, shape = RoundedCornerShape(8.dp))
        }
    }
}

/** X1 runs without admin rights (the user said no to UAC): nothing can be turned on. */
@Composable
private fun AdminCard() {
    Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { XoCard(accent = Xo.Bad.copy(alpha = 0.6f)) {
        Column(Modifier.padding(12.dp)) {
            Text(tl("بدون دسترسی Administrator", "No Administrator access"), color = Xo.Bad, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Gap(4)
            Text(
                tl("برای عوض کردن DNS ویندوز، ساختن آداپتور VPN و روشن کردن وایرگارد، X1 باید با دسترسی ادمین اجرا شود. ساب‌ها و پینگ بدون آن هم کار می‌کنند.", "To change Windows DNS, create the VPN adapter and turn on WireGuard, X1 must run as admin. Subs and ping work without it too."),
                color = Xo.Soft, fontSize = 12.sp
            )
            Gap(8)
            if (Paths.isWindows) SmallBtn(tl("اجرای دوباره با دسترسی ادمین", "Run again as admin"), Xo.Gold) {
                if (Elevation.relaunchElevated(listOf("--elevated"))) kotlin.system.exitProcess(0)
            }
        }
    } }
}
