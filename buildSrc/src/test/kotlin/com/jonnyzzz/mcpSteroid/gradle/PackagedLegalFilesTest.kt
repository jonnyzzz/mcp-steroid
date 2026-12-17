/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The plugin and devrig ZIPs must ship the repository-root EULA, NOTICE and LICENSE byte-for-byte, and the
 * root NOTICE must keep the upstream credits. The Gradle `verifyBundledLibraries` tasks call
 * [checkPackagedLegalFiles]; these fixtures pin what it accepts and rejects.
 */
class PackagedLegalFilesTest {

    private val titleBlock = UPSTREAM_NOTICE_BLOCKS[0]
    private val attributionBlock = UPSTREAM_NOTICE_BLOCKS[1]

    private val goodNotice = titleBlock + "\n" +
        "This software is a fork of the JetBrains/mcp-steroid repository:\n$UPSTREAM_REPOSITORY_URL\n\n" +
        "IntelliJ Platform\n$INTELLIJ_COMMUNITY_REPOSITORY_URL\n\n" +
        attributionBlock + "\n$CHANGE_NOTICE_MARKER in 2026: add the fork attribution.\n"

    private fun root(notice: String = goodNotice) = mapOf(
        "EULA" to "eula\n".toByteArray(),
        "NOTICE" to notice.toByteArray(),
        "LICENSE" to "Apache License 2.0\n".toByteArray(),
    )

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun `a package with the root files byte-for-byte passes`() {
        val r = root()
        val zip = zipOf(*r.map { (name, bytes) -> "mcp-steroid/$name" to bytes }.toTypedArray(), "mcp-steroid/lib/a.jar" to byteArrayOf(1))
        assertEquals(emptyList(), rootLegalFileProblems(r))
        assertEquals(emptyList(), packagedLegalFileProblems("the plugin ZIP", r, legalFilesInZip(zip, "mcp-steroid/")))
    }

    @Test
    fun `a NOTICE that keeps both URLs but drops the comparator attribution fails`() {
        val notice = goodNotice.lines().filterNot { "VersionComparator" in it }.joinToString("\n")
        assertTrue(UPSTREAM_REPOSITORY_URL in notice && INTELLIJ_COMMUNITY_REPOSITORY_URL in notice)
        val problems = rootLegalFileProblems(root(notice))
        assertEquals(4, problems.count { "credits the VersionComparator port line" in it }, problems.toString())
        assertEquals(1, problems.count { "block starting \"This software includes code from IntelliJ IDEA\"" in it }, problems.toString())
        assertEquals(5, problems.size, problems.toString())
    }

    @Test
    fun `a reworded upstream attribution block fails even when every credit line survives`() {
        val notice = goodNotice.replace("retain their original copyright headers", "keep their headers")
        assertEquals(
            listOf("the root NOTICE no longer contains the original upstream NOTICE block starting \"This software includes code from IntelliJ IDEA\" byte-for-byte"),
            rootLegalFileProblems(root(notice)),
        )
        val withoutTitle = goodNotice.replace(titleBlock, "MCP Steroid\n")
        assertEquals(1, rootLegalFileProblems(root(withoutTitle)).size)
    }

    @Test
    fun `an upstream URL only mentioned in prose does not count`() {
        val notice = goodNotice.replace("$UPSTREAM_REPOSITORY_URL\n", "") + "See $UPSTREAM_REPOSITORY_URL for history.\n"
        assertEquals(listOf("the root NOTICE no longer names $UPSTREAM_REPOSITORY_URL on a line of its own"), rootLegalFileProblems(root(notice)))
    }

    @Test
    fun `a CRLF checkout of the NOTICE passes`() {
        assertEquals(emptyList(), rootLegalFileProblems(root(goodNotice.replace("\n", "\r\n"))))
    }

    @Test
    fun `a package without LICENSE fails`() {
        val r = root()
        val zip = zipOf("d/EULA" to r.getValue("EULA"), "d/NOTICE" to r.getValue("NOTICE"))
        assertEquals(listOf("the devrig ZIP root has no LICENSE"), packagedLegalFileProblems("the devrig ZIP root", r, legalFilesInZip(zip, "d/")))
    }

    @Test
    fun `a package with a stale LICENSE fails`() {
        val r = root()
        val zip = zipOf("d/EULA" to r.getValue("EULA"), "d/NOTICE" to r.getValue("NOTICE"), "d/LICENSE" to "old licence\n".toByteArray())
        assertEquals(
            listOf("the devrig ZIP root has a LICENSE that differs from the repository root LICENSE"),
            packagedLegalFileProblems("the devrig ZIP root", r, legalFilesInZip(zip, "d/")),
        )
    }

    @Test
    fun `files in a nested ZIP are read and compared`() {
        val r = root()
        val plugin = zipOf(*r.map { (name, bytes) -> "mcp-steroid/$name" to bytes }.toTypedArray())
        val devrig = zipOf("devrig-1/ij-plugin.zip" to plugin)
        val nested = zipEntryBytes(devrig, "devrig-1/ij-plugin.zip") ?: error("nested zip not found")
        assertEquals("mcp-steroid/", topLevelDirOfZip(nested))
        assertEquals(emptyList(), packagedLegalFileProblems("nested", r, legalFilesInZip(nested, topLevelDirOfZip(nested))))
    }

    @Test
    fun `checkPackagedLegalFiles fails the build and names every problem`() {
        val dir = Files.createTempDirectory("legal").toFile()
        try {
            root().forEach { (name, bytes) -> File(dir, name).writeBytes(bytes) }
            checkPackagedLegalFiles(dir, mapOf("ok" to root()))
            val error = assertFailsWith<IllegalStateException> {
                checkPackagedLegalFiles(dir, mapOf("the plugin ZIP" to root() - "LICENSE"))
            }
            assertTrue("the plugin ZIP has no LICENSE" in error.message.orEmpty(), error.message)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `the repository root legal files pass`() {
        assertEquals(emptyList(), rootLegalFileProblems(readRootLegalFiles(findRepositoryRoot())))
    }
}
