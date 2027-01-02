package com.fengkao.timetable.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** P1-08：明文放行只允许两个精确学校主机，禁止整域通配。 */
class NetworkSecurityConfigTest {
    private fun locate(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir")!!).absoluteFile
        repeat(6) {
            val candidate = File(dir, relative)
            if (candidate.exists()) return candidate
            dir = dir?.parentFile ?: return@repeat
        }
        error("找不到文件：$relative（从 ${System.getProperty("user.dir")} 向上查找）")
    }

    @Test fun cleartextAllowedOnlyForExactSchoolHosts() {
        val xml = locate("DianYuan-Android/app/src/main/res/xml/network_security_config.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml)
        val root = doc.documentElement
        assertEquals("network-security-config", root.tagName)

        val base = doc.getElementsByTagName("base-config").item(0) as Element
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        val certs = doc.getElementsByTagName("certificates")
        assertTrue(certs.length > 0)
        for (i in 0 until certs.length) {
            val src = (certs.item(i) as Element).getAttribute("src")
            assertEquals("system", src)
        }

        val domainConfigs = doc.getElementsByTagName("domain-config")
        assertEquals(1, domainConfigs.length)
        val config = domainConfigs.item(0) as Element
        assertEquals("true", config.getAttribute("cleartextTrafficPermitted"))
        val domains = config.getElementsByTagName("domain")
        val hosts = (0 until domains.length).map { (domains.item(it) as Element).textContent.trim() }
        assertEquals(setOf("ids.gxdlxy.com", "jw.gxdlxy.com"), hosts.toSet())
        for (i in 0 until domains.length) {
            val includeSub = (domains.item(i) as Element).getAttribute("includeSubdomains")
            assertFalse("禁止 includeSubdomains=true：$hosts", includeSub.equals("true", ignoreCase = true))
        }
    }
}
