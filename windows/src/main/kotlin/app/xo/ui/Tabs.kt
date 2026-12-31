package app.xo.ui

import app.xo.data.tl
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tab icons (Material Symbols paths, Apache 2.0), kept here so the app needs no icons-extended. */
object XoIcons {
    private fun icon(name: String, d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(d), fill = SolidColor(Color.Black)).build()

    val Globe = icon(
        "globe",
        "M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2zm6.93 6h-2.95c-.32-1.25-.78-2.45-1.38-3.56 1.84.63 3.37 1.91 4.33 3.56zM12 4.04c.83 1.2 1.48 2.53 1.91 3.96h-3.82c.43-1.43 1.08-2.76 1.91-3.96zM4.26 14C4.1 13.36 4 12.69 4 12s.1-1.36.26-2h3.38c-.08.66-.14 1.32-.14 2 0 .68.06 1.34.14 2H4.26zm.82 2h2.95c.32 1.25.78 2.45 1.38 3.56-1.84-.63-3.37-1.9-4.33-3.56zm2.95-8H5.08c.96-1.66 2.49-2.93 4.33-3.56C8.81 5.55 8.35 6.75 8.03 8zM12 19.96c-.83-1.2-1.48-2.53-1.91-3.96h3.82c-.43 1.43-1.08 2.76-1.91 3.96zM14.34 14H9.66c-.09-.66-.16-1.32-.16-2 0-.68.07-1.35.16-2h4.68c.09.65.16 1.32.16 2 0 .68-.07 1.34-.16 2zm.25 5.56c.6-1.11 1.06-2.31 1.38-3.56h2.95c-.96 1.65-2.49 2.93-4.33 3.56zM16.36 14c.08-.66.14-1.32.14-2 0-.68-.06-1.34-.14-2h3.38c.16.64.26 1.31.26 2s-.1 1.36-.26 2h-3.38z"
    )
    val Shield = icon(
        "shield",
        "M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4zm0 10.99h7c-.53 4.12-3.28 7.79-7 8.94V12H5V6.3l7-3.11v8.8z"
    )
    val Bolt = icon(
        "bolt",
        "M11 21h-1l1-7H7.5c-.58 0-.57-.32-.38-.66.19-.34.05-.08.07-.12C8.48 10.94 10.42 7.54 13 3h1l-1 7h3.5c.49 0 .56.33.47.51l-.07.15C12.96 17.55 11 21 11 21z"
    )
}

data class TabSpec(val name: String, val icon: ImageVector, val color: Color, val deep: Color)

val XoTabs = listOf(
    TabSpec("DNS", XoIcons.Globe, Xo.Gold, Xo.GoldDeep),
    TabSpec("VPN", XoIcons.Shield, Xo.Teal, Xo.TealDeep),
    TabSpec("WireGuard", XoIcons.Bolt, Xo.Violet, Xo.VioletDeep),
)

/**
 * 0.6.0: the three modes as plain tabs across the top (icon, name, a 2dp line
 * under the one in front, a green dot on the one that is on); no sliding pill.
 */
@Composable
fun XoTabBar(sel: Int, connected: List<Boolean>, onSel: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(44.dp)) {
            XoTabs.forEachIndexed { i, t ->
                val on = i == sel
                Box(Modifier.weight(1f).fillMaxHeight().clickable { onSel(i) }, contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(t.icon, null, tint = if (on) t.color else Xo.Dim, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            t.name, color = if (on) t.color else Xo.Soft, fontSize = 13.sp, maxLines = 1, softWrap = false,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        )
                        if (connected.getOrElse(i) { false }) {
                            Spacer(Modifier.width(5.dp))
                            Box(Modifier.size(7.dp).clip(CircleShape).background(Xo.Live))
                        }
                    }
                    if (on) Box(
                        Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp).fillMaxWidth().height(2.dp)
                            .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)).background(t.color)
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Xo.Line))
    }
}

/**
 * 0.6.0: v2rayNG's top bar: the name on one side; + (import), ⋮ (acts on the
 * sub in front) and settings on the other.
 */
@Composable
fun TopBar(vm: Vm, version: String, logo: @Composable () -> Unit, onExit: () -> Unit, moreExtra: @Composable (close: () -> Unit) -> Unit = {}) {
    var add by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        logo()
        Spacer(Modifier.width(6.dp))
        Text("X1", color = Xo.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Text(
            "v$version", color = Xo.Dim, fontSize = 10.sp,
            style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
        )
        Spacer(Modifier.weight(1f))
        TopIcon(Icons.Filled.Settings, tl("تنظیمات", "Settings")) { vm.settingsOpen = true }
        Box {
            TopIcon(Icons.Filled.Add, tl("افزودن", "Add")) { add = true }
            DropdownMenu(add, { add = false }, containerColor = Xo.Card2) {
                val close = { add = false }
                if (vm.tab == 2) {
                    DropdownMenuItem({ Text(tl("از فایل کانفیگ", "From config file")) }, { close(); vm.importReq = "wgfile" })
                    DropdownMenuItem({ Text(tl("چسباندن متن", "Paste text")) }, { close(); vm.importReq = "wgpaste" })
                    DropdownMenuItem({ Text(tl("از ساب‌هایی که اضافه کرده‌اید", "From subs you've added")) }, { close(); vm.importReq = "wgsub" })
                } else ImportMenuItems(vm, close)
            }
        }
        Box {
            TopIcon(Icons.Filled.MoreVert, tl("منو", "Menu")) { more = true }
            DropdownMenu(more, { more = false }, containerColor = Xo.Card2) {
                val close = { more = false }
                if (vm.tab != 2) MoreMenuItems(vm, vpn = vm.tab == 1, close)
                moreExtra(close)
                DropdownMenuItem({ Text(tl("خاموش کردن همه و خروج", "Turn off all and exit")) }, { close(); onExit() })
            }
        }
    }
}

@Composable
private fun TopIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = Xo.Soft, modifier = Modifier.size(22.dp))
    }
}
