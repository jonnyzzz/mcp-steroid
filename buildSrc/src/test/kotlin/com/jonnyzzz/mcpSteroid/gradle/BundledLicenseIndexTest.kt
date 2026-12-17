/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

class BundledLicenseIndexTest {
    private val shared = "| both | lib | `library-1.0.jar` | Origin and license. |"
    private val native = "| plugin | ocr-tesseract/native | `engine.dll` | Origin and license. |"
    private val files = listOf("lib/library-1.0.jar", "lib/plugin-0.128.jar", "ocr-tesseract/native/engine.dll:X")

    @Test
    fun `shared and product-specific entries match packaged dependencies`() {
        checkBundledLicenseIndex("$shared\n$native", "plugin", "0.128", files)
        checkBundledLicenseIndex("$shared\n$native", "devrig", "0.128", listOf("lib/library-1.0.jar"))
    }

    @Test
    fun `missing and stale entries fail the archive gate`() {
        val error = assertFailsWith<IllegalStateException> {
            val outdated = shared.replace("library-1.0.jar", "library-0.9.jar")
            checkBundledLicenseIndex(outdated, "plugin", "0.128", files)
        }
        assertContains(error.message.orEmpty(), "Missing entries: [lib/library-1.0.jar, ocr-tesseract/native/engine.dll]")
        assertContains(error.message.orEmpty(), "Stale entries: [lib/library-0.9.jar]")
    }

    @Test
    fun `unversioned jar must declare its resolved version`() {
        val entry = "| devrig | lib | `clikt-jvm.jar` (4.4.0) | Origin and license. |"
        val path = "lib/clikt-jvm.jar"
        checkBundledLicenseIndex(entry, "devrig", "0.128", listOf(path), mapOf(path to "4.4.0"))
        val error = assertFailsWith<IllegalStateException> {
            checkBundledLicenseIndex(entry, "devrig", "0.128", listOf(path), mapOf(path to "4.4.1"))
        }
        assertContains(error.message.orEmpty(), "Missing entries: [lib/clikt-jvm.jar (4.4.1)]")
    }

    @Test
    fun `duplicate entries fail the archive gate`() {
        val error = assertFailsWith<IllegalStateException> {
            checkBundledLicenseIndex("$shared\n$shared", "devrig", "0.128", listOf("lib/library-1.0.jar"))
        }
        assertContains(error.message.orEmpty(), "Duplicate license entry")
    }
}
