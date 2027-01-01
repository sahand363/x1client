package app.xo.win

import app.xo.data.Split
import app.xo.xray.XrayConfig
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunFrontTest {
    private fun cfg(o: TunFront.Options) = JSONObject(TunFront.config(o))

    @Test fun overAnotherVpnStrictRouteOffAndWayOutGiven() {
        val c = cfg(TunFront.Options(socksPort = 20001, outIface = "PolNet", overVpn = true, excludeIps = listOf("94.184.6.138", "example.com", "::1")))
        val tun = c.getJSONArray("inbounds").getJSONObject(0)
        assertEquals("tun", tun.getString("type"))
        assertFalse(tun.getBoolean("strict_route"))
        assertTrue(tun.getBoolean("auto_route"))
        assertEquals(listOf("94.184.6.138/32"), tun.getJSONArray("route_exclude_address").toList())
        val route = c.getJSONObject("route")
        assertEquals("PolNet", route.getString("default_interface"))
        assertEquals("xray", route.getString("final"))
        assertEquals(20001, c.getJSONArray("outbounds").getJSONObject(0).getInt("server_port"))
    }

    @Test fun plainNetworkStrictAndAutoDetect() {
        val c = cfg(TunFront.Options(socksPort = 1))
        assertTrue(c.getJSONArray("inbounds").getJSONObject(0).getBoolean("strict_route"))
        assertTrue(c.getJSONObject("route").getBoolean("auto_detect_interface"))
        // fake-IP for A, IPv6 answered empty
        val dns = c.getJSONObject("dns").getJSONArray("rules")
        assertEquals("fake", dns.getJSONObject(0).getString("server"))
        assertEquals("predefined", dns.getJSONObject(1).getString("action"))
    }

    @Test fun splitOnlySendsTheRestDirectThroughXray() {
        val s = Split(mode = Split.Mode.ONLY, apps = listOf("chrome.exe"))
        val c = cfg(TunFront.Options(socksPort = 1, directPort = 2, split = s))
        assertEquals("xray-direct", c.getJSONObject("route").getString("final"))
        val r = c.getJSONObject("route").getJSONArray("rules")
        assertTrue((0 until r.length()).any { r.getJSONObject(it).optString("outbound") == "xray" && r.getJSONObject(it).has("process_name") })
    }

    @Test fun xrayWithFrontHasNoTunInbound() {
        val proxy = JSONObject().put("protocol", "vless").put("settings", JSONObject())
        val c = JSONObject(XrayConfig.full(proxy, XrayConfig.Options(socksPort = 10, frontPort = 11, frontDirectPort = 12, outIface = "PolNet",
            split = Split(mode = Split.Mode.EXCEPT, apps = listOf("a.exe")))))
        val ins = c.getJSONArray("inbounds")
        val protos = (0 until ins.length()).map { ins.getJSONObject(it).getString("protocol") }
        assertFalse("tun" in protos)
        assertEquals(11, ins.getJSONObject(0).getInt("port"))
        val outs = c.getJSONArray("outbounds")
        assertEquals("PolNet", outs.getJSONObject(0).getJSONObject("streamSettings").getJSONObject("sockopt").getString("interface"))
        assertEquals("PolNet", outs.getJSONObject(1).getJSONObject("streamSettings").getJSONObject("sockopt").getString("interface"))
        val rules = c.getJSONObject("routing").getJSONArray("rules")
        val all = (0 until rules.length()).map { rules.getJSONObject(it) }
        assertTrue(all.none { it.has("process") })
        assertTrue(all.any { it.optJSONArray("inboundTag")?.toList() == listOf(XrayConfig.TUN_DIRECT_IN) && it.getString("outboundTag") == XrayConfig.DIRECT })
    }
}
