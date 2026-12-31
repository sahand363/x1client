package app.xo.ui

import app.xo.data.tl
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.xo.data.Geo
import app.xo.win.XrayWin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The full VPN on Xray: same subscriptions as the DNS tab, one config at a time. */
@Composable
fun VpnScreen(vm: Vm) {
    val st by vm.store.state.collectAsState()
    val xs by XrayWin.status.collectAsState()
    val on = xs.on

    LaunchedEffect(on, xs.cfgId, xs.socksPort) { vm.vpnMs = Vm.TESTING; vm.vpnPlace = null }
    if (on) LiveLoop(xs.cfgId, xs.socksPort, vm.liveTick, everyMs = 60_000) {
        vm.vpnMs = Vm.TESTING
        // through Xray's own SOCKS port
        vm.vpnMs = withContext(Dispatchers.IO) { XrayWin.measure() }
        if (vm.vpnPlace == null && xs.socksPort > 0) vm.vpnPlace = Geo.viaSocks(xs.socksPort)
        // 0.2.0: the auto-ping keeps to configs with this exit IP
        vm.vpnPlace?.let { vm.rememberExit(xs.cfgId, it.ip) }
    }

    // 0.3.0: "Iranian sites without VPN" moved to Settings; the subs fill the window
    Column(Modifier.fillMaxSize()) {
        if (xs.blocked) {
            Banner(tl("اینترنت با کیل‌سوییچ بسته است", "Internet is blocked by the kill switch"))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                SmallBtn(tl("دوباره وصل شو", "Reconnect")) { vm.startVpn() }
                Spacer(Modifier.width(8.dp))
                SmallBtn(tl("خاموش کن و اینترنت را باز کن", "Turn off and unblock internet"), color = Xo.Bad) { vm.stopVpn() }
            }
        }
        SubsArea(vm, vpn = true, selected = st.vpnSelected, onSelect = { vm.pickVpn(it) }, modifier = Modifier.weight(1f))
    }
}

/** 0.3.0: the VPN tab's connect bar (v2rayNG's): status, live ping, exit country and IP; a click measures again. */
@Composable
fun VpnBottom(vm: Vm) {
    val st by vm.store.state.collectAsState()
    val xs by XrayWin.status.collectAsState()
    val sel = vm.store.cfg(st.vpnSelected)
    BottomBar(
        title = when {
            xs.on -> xs.cfgName
            xs.starting || vm.vpnBusy -> tl("در حال وصل شدن…", "Connecting…")
            xs.blocked -> tl("اینترنت با کیل‌سوییچ بسته است", "Internet is blocked by the kill switch")
            else -> tl("متصل نیست", "Not connected")
        },
        detail = when {
            xs.on -> listOfNotNull(
                pingPart(vm.vpnMs), vm.vpnPlace?.let { "${it.flag} ${it.country}" }, vm.vpnPlace?.ip,
                if (xs.iranDirect) tl("ایران مستقیم", "Iran direct") else null, if (xs.killSwitch) tl("کیل‌سوییچ", "Kill switch") else null,
            ).joinToString("  ·  ")
            xs.note.isNotEmpty() -> xs.note
            sel != null -> sel.second.name + (vm.pings[sel.second.id]?.let { "  ·  " + pingPart(it) } ?: "")
            else -> tl("یک کانفیگ انتخاب کنید", "Choose a config")
        },
        on = xs.on, busy = xs.starting || vm.vpnBusy, bad = !xs.on && (xs.note.isNotEmpty() || xs.blocked),
        onTap = { if (xs.on) vm.liveTick++ else sel?.let { vm.pingOne(it.second, vpn = true) } },
        onToggle = { if (xs.on || xs.starting) vm.stopVpn() else vm.startVpn() },
    )
}

/** 0.3.0: the diagnostics report, now in the ⋮ menu. */
@Composable
fun ReportMenuItem(vm: Vm, close: () -> Unit) {
    DropdownMenuItem({ Text(if (vm.reportBusy) tl("در حال ساختن گزارش…", "Building report…") else tl("گزارش / لاگ (کپی و ذخیره)", "Report / log (copy and save)")) }, { close(); vm.report() })
}
