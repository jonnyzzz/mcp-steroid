/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

/**
 * The repository this project is based on. The repo-root NOTICE names it, and the
 * distribution checks fail when a bundled NOTICE no longer does
 * (Apache 2.0 §4(d): a derivative work must carry the upstream attribution notices).
 */
const val UPSTREAM_REPOSITORY_URL = "https://github.com/JetBrains/mcp-steroid"

/**
 * The repository of the IntelliJ Platform: the plugin is built against it, devrig downloads
 * IDE builds from its releases, and code ported from it lives in `mcp-core`. The repo-root
 * NOTICE names it as a dependency.
 */
const val INTELLIJ_COMMUNITY_REPOSITORY_URL = "https://github.com/JetBrains/intellij-community"

/** The legal files at the repository root that every release ZIP ships unchanged. */
val LEGAL_FILE_NAMES: List<String> = listOf("EULA", "NOTICE", "LICENSE")

/**
 * Text the root NOTICE must keep: both upstream repositories, and the retained IntelliJ IDEA notice that
 * credits the ported VersionComparatorUtil (shipped) and VersionComparatorTest (test sources).
 */
val REQUIRED_NOTICE_CREDITS: List<String> = listOf(
    UPSTREAM_REPOSITORY_URL,
    INTELLIJ_COMMUNITY_REPOSITORY_URL,
    "This software includes code from IntelliJ IDEA",
    "Copyright (C) JetBrains s.r.o.",
    "platform/util-rt/src/com/intellij/util/text/VersionComparatorUtil.java",
    "platform/util/testSrc/com/intellij/util/text/VersionComparatorTest.java",
)

/** Reads [LEGAL_FILE_NAMES] from [rootDir]; a missing file is left out of the map. */
fun readRootLegalFiles(rootDir: File): Map<String, ByteArray> =
    LEGAL_FILE_NAMES.mapNotNull { name -> File(rootDir, name).takeIf { it.isFile }?.let { name to it.readBytes() } }.toMap()

/** Problems with the root legal files themselves: all three present, and NOTICE keeps [REQUIRED_NOTICE_CREDITS]. */
fun rootLegalFileProblems(root: Map<String, ByteArray>): List<String> {
    val problems = LEGAL_FILE_NAMES.filter { it !in root }.map { "the repository root has no $it" }.toMutableList()
    val notice = root["NOTICE"]?.toString(Charsets.UTF_8) ?: return problems
    REQUIRED_NOTICE_CREDITS.filter { it !in notice }.forEach { problems += "the root NOTICE no longer contains \"$it\"" }
    return problems
}

/**
 * Problems with the legal files found at one place in a package ([where], e.g. "the devrig ZIP root"):
 * each of [LEGAL_FILE_NAMES] must be there and equal the root file byte-for-byte.
 */
fun packagedLegalFileProblems(where: String, root: Map<String, ByteArray>, packaged: Map<String, ByteArray>): List<String> =
    LEGAL_FILE_NAMES.mapNotNull { name ->
        val expected = root[name] ?: return@mapNotNull null
        val actual = packaged[name]
        when {
            actual == null -> "$where has no $name"
            !actual.contentEquals(expected) -> "$where has a $name that differs from the repository root $name"
            else -> null
        }
    }

/** Reads [LEGAL_FILE_NAMES] from directory [dir] (`""` for the root, else ending in `/`) of the ZIP in [zipBytes]. */
fun legalFilesInZip(zipBytes: ByteArray, dir: String): Map<String, ByteArray> {
    val wanted = LEGAL_FILE_NAMES.associateBy { dir + it }
    val found = mutableMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
        generateSequence { zip.nextEntry }.forEach { entry ->
            val name = wanted[entry.name]
            if (name != null && !entry.isDirectory) found[name] = zip.readBytes()
        }
    }
    return found
}

/** The bytes of entry [path] in the ZIP in [zipBytes], or null. */
fun zipEntryBytes(zipBytes: ByteArray, path: String): ByteArray? =
    ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
        generateSequence { zip.nextEntry }.firstOrNull { it.name == path }?.let { zip.readBytes() }
    }

/** The single top-level directory (with a trailing `/`) of the ZIP in [zipBytes]; fails if there is not exactly one. */
fun topLevelDirOfZip(zipBytes: ByteArray): String {
    val tops = ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
        generateSequence { zip.nextEntry }.map { it.name.substringBefore('/') + "/" }.toSortedSet()
    }
    return tops.singleOrNull() ?: error("Expected one top-level directory in the ZIP, found $tops")
}

/**
 * Fails the build unless the root legal files are complete and every listed place in a package carries
 * them byte-for-byte. [locations] maps a description such as "the plugin ZIP" to the legal files found there.
 */
fun checkPackagedLegalFiles(rootDir: File, locations: Map<String, Map<String, ByteArray>>) {
    val root = readRootLegalFiles(rootDir)
    val problems = rootLegalFileProblems(root) + locations.flatMap { (where, files) -> packagedLegalFileProblems(where, root, files) }
    check(problems.isEmpty()) {
        "Legal files (EULA, NOTICE, LICENSE) do not match the repository root:\n" + problems.joinToString("\n") { "  - $it" }
    }
}
