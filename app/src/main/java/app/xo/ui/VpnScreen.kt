package app.xo.ui

import app.xo.data.tl
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import app.xo.data.Geo
import app.xo.xray.Xray

/** The full VPN on Xray: same subscriptions as the DNS tab, one config at a time. */
@Composable
fun VpnScreen(vm: Vm) {
    val st by vm.store.state.collectAsState()
    val xs by Xray.status.collectAsState()
    val on = xs.on

    LaunchedEffect(on, xs.cfgId, xs.socksPort) { vm.vpnMs = Vm.TESTING; vm.vpnPlace = null }
    if (on) LiveLoop(xs.cfgId, xs.socksPort, vm.liveTick, everyMs = 60_000) {
        vm.vpnMs = Vm.TESTING
        // through the core itself: the app is outside its own tunnel
        // (0.4.5: asked from the ":vpn" process, where the core runs; every 60 s and only while X1 is in front)
        vm.vpnMs = Xray.measure()
        if (vm.vpnPlace == null && xs.socksPort > 0) vm.vpnPlace = Geo.viaSocks(xs.socksPort)
        // 0.4.8: the auto-ping keeps to configs with this exit IP
        vm.vpnPlace?.let { vm.rememberExit(xs.cfgId, it.ip) }
    }

    // 0.6.0: "Iranian sites without VPN" moved to Settings; the subs fill the screen
    Column(Modifier.fillMaxSize()) {
        SubsArea(vm, vpn = true, selected = st.vpnSelected, onSelect = { vm.pickVpn(it) }, modifier = Modifier.weight(1f))
    }
}

/** 0.6.0: the VPN tab's connect bar (v2rayNG's): status, live ping, exit country and IP; a tap measures again. */
@Composable
fun VpnBottom(vm: Vm) {
    val st by vm.store.state.collectAsState()
    val xs by Xray.status.collectAsState()
    val sel = vm.store.cfg(st.vpnSelected)
    BottomBar(
        title = when {
            xs.on -> xs.cfgName
            xs.starting || vm.vpnBusy -> tl("در حال وصل شدن…", "Connecting…")
            else -> tl("متصل نیست", "Not connected")
        },
        detail = when {
            xs.on -> listOfNotNull(
                pingPart(vm.vpnMs), vm.vpnPlace?.let { "${it.flag} ${it.country}" }, vm.vpnPlace?.ip,
                if (xs.iranDirect) tl("ایران مستقیم", "Iran direct") else null,
            ).joinToString("  ·  ")
            xs.note.isNotEmpty() -> xs.note
            sel != null -> sel.second.name + (vm.pings[sel.second.id]?.let { "  ·  " + pingPart(it) } ?: "")
            else -> tl("یک کانفیگ انتخاب کنید", "Choose a config")
        },
        on = xs.on, busy = xs.starting || vm.vpnBusy, bad = !xs.on && xs.note.isNotEmpty(),
        onTap = { if (xs.on) vm.liveTick++ else sel?.let { vm.pingOne(it.second, vpn = true) } },
        onToggle = { if (xs.on || xs.starting) vm.stopVpn() else vm.startVpn() },
    )
}
