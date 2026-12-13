/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import java.io.File
import java.security.MessageDigest

/**
 * The JetBrains/mcp-steroid commit this fork started from. Files that existed there and differ now must
 * carry a change notice (Apache 2.0 §4(b)).
 */
const val UPSTREAM_SNAPSHOT_COMMIT = "1c71281651238ddff5b19e11c00ebf0dafe05f93"

/** Every change notice starts with this text; see CONTRIBUTING.md for the comment form per file type. */
const val CHANGE_NOTICE_MARKER = "Modified by the fork maintainers"

/** The NOTICE heading that lists changed files which cannot hold an inline notice, such as `VERSION`. */
const val FILES_WITHOUT_INLINE_NOTICE_HEADING = "Files changed without an inline notice"

/**
 * Parses the upstream snapshot manifest: one `<git blob SHA-1> <path>` line per file, `#` lines are
 * comments. Returns path to blob SHA-1.
 */
fun parseUpstreamManifest(text: String): Map<String, String> =
    text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .associate { line ->
            val sha = line.substringBefore(' ')
            val path = line.substringAfter(' ')
            require(sha.length == 40 && path.isNotEmpty() && path != line) { "Malformed manifest line: $line" }
            path to sha
        }

/** The SHA-1 git uses for a blob with these bytes (`git hash-object`). */
fun gitBlobSha1(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-1")
    digest.update("blob ${bytes.size}\u0000".toByteArray(Charsets.US_ASCII))
    digest.update(bytes)
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/**
 * The paths listed as `- <path> (...)` under [FILES_WITHOUT_INLINE_NOTICE_HEADING] in the NOTICE text,
 * up to the next separator line.
 */
fun filesListedWithoutInlineNotice(noticeText: String): Set<String> {
    val lines = noticeText.lines()
    val start = lines.indexOfFirst { it.trim() == FILES_WITHOUT_INLINE_NOTICE_HEADING }
    if (start < 0) return emptySet()
    return lines.drop(start + 1)
        .takeWhile { !it.startsWith("-----") }
        .map { it.trim() }
        .filter { it.startsWith("- ") }
        .map { it.removePrefix("- ").substringBefore(' ') }
        .toSet()
}

/**
 * Upstream files under [repoRoot] that differ from [manifest] and carry no change notice. A file counts
 * as unchanged when its bytes, or its bytes with CRLF line ends turned into LF (a Windows checkout),
 * hash to the manifest's blob SHA-1. Deleted files need no notice. A changed file passes when it
 * contains [CHANGE_NOTICE_MARKER] or when NOTICE ([noticeText]) lists it under
 * [FILES_WITHOUT_INLINE_NOTICE_HEADING]. Returns the offending paths, sorted.
 */
fun findUnmarkedUpstreamChanges(repoRoot: File, manifest: Map<String, String>, noticeText: String): List<String> {
    val listedInNotice = filesListedWithoutInlineNotice(noticeText)
    return manifest.entries
        .filter { (path, sha) ->
            val file = File(repoRoot, path)
            if (!file.isFile) return@filter false
            val bytes = file.readBytes()
            if (gitBlobSha1(bytes) == sha || gitBlobSha1(crlfToLf(bytes)) == sha) return@filter false
            path !in listedInNotice && !hasChangeNotice(bytes.toString(Charsets.UTF_8))
        }
        .map { it.key }
        .sorted()
}

private val CHANGE_NOTICE_LINE = Regex("""^\s*(//|#|<!--|\{\{-?\s*/\*)?\s*""" + Regex.escape(CHANGE_NOTICE_MARKER) + """ in \d{4}: \S""")

/**
 * True when [text] has a change notice line: the marker, a year and a description, alone on its line
 * (after an optional comment opener), among the first 30 or the last 5 lines. Prose that only mentions
 * the marker elsewhere does not count.
 */
fun hasChangeNotice(text: String): Boolean {
    val lines = text.lines()
    val candidates = lines.take(30) + lines.takeLast(5)
    return candidates.any { CHANGE_NOTICE_LINE.containsMatchIn(it) }
}

private fun crlfToLf(bytes: ByteArray): ByteArray =
    String(bytes, Charsets.ISO_8859_1).replace("\r\n", "\n").toByteArray(Charsets.ISO_8859_1)
