/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.websitegen

import java.io.File
import kotlin.test.assertContains
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

/**
 * The plugin page in the IDE shows the `<description>` of plugin.xml; the custom plugin repository
 * (`updatePlugins.xml`) shows [DESCRIPTION_HTML]. Both must carry the same fork statement, upstream URL
 * and disclaimer, and otherwise say the same thing.
 */
class PluginDescriptionAlignmentTest {

    private val forkStatement =
        "Eugene Petrenko maintains this fork of <a href=\"https://github.com/JetBrains/mcp-steroid\">JetBrains/mcp-steroid</a>. " +
            "The upstream source is licensed under the Apache License, Version 2.0. This fork is not affiliated with, " +
            "sponsored by, or endorsed by JetBrains. See LICENSE and NOTICE for licensing and attribution."

    private fun normalize(html: String) = html.replace(Regex("\\s+"), " ").replace("> <", "><").trim()

    private val pluginXmlDescription: String = run {
        val path = System.getProperty("mcp.steroid.pluginXml") ?: error("mcp.steroid.pluginXml is not set by the build")
        val xml = File(path).readText()
        xml.substringAfter("<description><![CDATA[").substringBefore("]]></description>")
    }

    @Test
    fun `plugin xml carries the fork statement`() {
        assertContains(normalize(pluginXmlDescription), forkStatement)
    }

    @Test
    fun `updatePlugins description carries the fork statement`() {
        assertContains(normalize(DESCRIPTION_HTML), forkStatement)
    }

    @Test
    fun `rendered updatePlugins xml carries the fork statement in its description`() {
        // Offline render: the same function generateWebsite uses, with fixed coordinates instead of a release.
        val xml = renderUpdatePluginsXml(
            PluginCoordinates("com.jonnyzzz.mcp-steroid", "0.128.0-abc1234", "261"),
            "https://github.com/jonnyzzz/mcp-steroid/releases/download/v0.128/mcp-steroid-0.128.zip",
            "<h3>Notes</h3>",
        )
        val description = xml.substringAfter("<description><![CDATA[").substringBefore("]]></description>")
        assertEquals(DESCRIPTION_HTML, description)
        assertContains(normalize(description), forkStatement)
    }

    @Test
    fun `both descriptions say the same`() {
        assertEquals(normalize(pluginXmlDescription), normalize(DESCRIPTION_HTML))
    }
}
