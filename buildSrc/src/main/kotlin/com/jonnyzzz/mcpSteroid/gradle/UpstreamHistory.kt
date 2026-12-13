/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import java.io.File
import java.nio.file.Files

/** The reviewed mapping file for moves Git rename detection gets wrong, relative to the repository root. */
const val UPSTREAM_PATH_MAPPINGS_PATH = "buildSrc/src/test/resources/upstream-path-mappings.txt"

private const val SYMLINK_MODE = "120000"

/** Thrown when the clone lacks the pinned upstream baseline, e.g. a shallow CI checkout. */
class MissingUpstreamHistoryException(message: String) : IllegalStateException(message)

/** A failed `git` invocation, with its stderr. */
class GitCommandException(message: String) : IllegalStateException(message)

/** Runs `git` in [repoRoot] with a fixed locale; stdout is returned as bytes, stderr is kept for the caller. */
class GitRepository(val repoRoot: File) {
    class Result(val exitCode: Int, val stdout: ByteArray, val stderr: String)

    fun exec(vararg args: String): Result {
        val stderrFile = Files.createTempFile("git-stderr", ".txt").toFile()
        try {
            val process = ProcessBuilder(listOf("git", "-C", repoRoot.absolutePath) + args)
                .redirectError(stderrFile)
                .apply { environment()["LC_ALL"] = "C" }
                .start()
            process.outputStream.close()
            val stdout = process.inputStream.use { it.readBytes() }
            val exitCode = process.waitFor()
            return Result(exitCode, stdout, stderrFile.readText())
        } finally {
            if (!stderrFile.delete()) System.err.println("Could not delete the temporary file $stderrFile")
        }
    }

    /** Runs git and fails unless it exits with 0. */
    fun run(vararg args: String): ByteArray {
        val result = exec(*args)
        if (result.exitCode != 0) {
            throw GitCommandException("git ${args.joinToString(" ")} failed in $repoRoot with exit code ${result.exitCode}:\n${result.stderr}")
        }
        return result.stdout
    }

    fun text(vararg args: String): String = run(*args).toString(Charsets.UTF_8).trim()

    fun blob(sha: String): ByteArray = run("cat-file", "blob", sha)
}

/**
 * Fails with [MissingUpstreamHistoryException] unless [base] is a commit in this clone with tree [expectedTree]
 * and HEAD descends from it. A shallow clone usually lacks it; the message says how to fetch it.
 */
fun requireUpstreamHistory(git: GitRepository, base: String = UPSTREAM_SNAPSHOT_COMMIT, expectedTree: String = UPSTREAM_SNAPSHOT_TREE) {
    val type = git.exec("cat-file", "-t", base)
    if (type.exitCode != 0 || type.stdout.toString(Charsets.UTF_8).trim() != "commit") {
        val shallow = git.exec("rev-parse", "--is-shallow-repository").stdout.toString(Charsets.UTF_8).trim()
        throw MissingUpstreamHistoryException(
            "The pinned upstream baseline $base is not in this clone (shallow repository: $shallow). " +
                "The history-aware change-notice check (:buildSrc:upstreamHistoryTest) needs it: check out with full " +
                "history (actions/checkout fetch-depth: 0) or run 'git fetch $UPSTREAM_REPOSITORY_URL $base'. " +
                "The offline manifest check (:buildSrc:test) works without history."
        )
    }
    val tree = git.text("rev-parse", "$base^{tree}")
    if (tree != expectedTree) {
        throw MissingUpstreamHistoryException("Commit $base has tree $tree, expected $expectedTree; the pinned baseline is not the recorded upstream commit")
    }
    val ancestor = git.exec("merge-base", "--is-ancestor", base, "HEAD")
    if (ancestor.exitCode != 0) {
        throw MissingUpstreamHistoryException("HEAD does not descend from the upstream baseline $base (git merge-base exit ${ancestor.exitCode}): ${ancestor.stderr}")
    }
}

/** One `git ls-tree` entry. */
data class TreeEntry(val mode: String, val type: String, val blob: String, val path: String)

/** All entries of [treeish], recursively, with paths verbatim (`-z`). */
fun gitTreeEntries(git: GitRepository, treeish: String): List<TreeEntry> =
    git.run("ls-tree", "-r", "-z", "--full-tree", treeish).toString(Charsets.UTF_8).split('\u0000').filter { it.isNotEmpty() }.map { row ->
        val meta = row.substringBefore('\t')
        val (mode, type, blob) = meta.split(' ')
        TreeEntry(mode, type, blob, row.substringAfter('\t'))
    }

/** The regular files (modes 100644 and 100755) of [entries] as path to blob SHA-1. */
fun regularFiles(entries: List<TreeEntry>): Map<String, String> =
    entries.filter { it.mode == "100644" || it.mode == "100755" }.associate { it.path to it.blob }

/** One record of `git diff --raw -z`: status letter, optional similarity score, modes, blobs and paths. */
data class RawChange(
    val status: Char,
    val score: Int?,
    val srcMode: String,
    val dstMode: String,
    val srcBlob: String,
    val dstBlob: String,
    val srcPath: String,
    val dstPath: String,
)

/** Parses `git diff --raw -z --abbrev=40` output. Paths may contain spaces, tabs and newlines. */
fun parseRawDiff(output: ByteArray): List<RawChange> {
    val fields = output.toString(Charsets.UTF_8).split('\u0000')
    val changes = mutableListOf<RawChange>()
    var index = 0
    while (index < fields.size && fields[index].isNotEmpty()) {
        val header = fields[index++]
        require(header.startsWith(":")) { "Unexpected git diff --raw record: '$header'" }
        val (srcMode, dstMode, srcBlob, dstBlob, statusField) = header.removePrefix(":").split(' ')
        val status = statusField.first()
        val score = statusField.drop(1).takeIf { it.isNotEmpty() }?.toInt()
        val srcPath = fields[index++]
        val dstPath = if (status == 'R' || status == 'C') fields[index++] else srcPath
        changes += RawChange(status, score, srcMode, dstMode, srcBlob, dstBlob, srcPath, dstPath)
    }
    return changes
}

/**
 * The changes from [base] to [target] with rename and copy detection (`-M -C --find-copies-harder`), reading
 * Git objects only. Fails if Git skipped rename detection because of its file limit.
 */
fun diffWithRenamesAndCopies(git: GitRepository, base: String, target: String = "HEAD"): List<RawChange> {
    val result = git.exec(
        "-c", "diff.renames=copies", "diff", "--raw", "-z", "--abbrev=40", "--no-ext-diff", "--no-textconv",
        "-M", "-C", "--find-copies-harder", "-l100000", base, target, "--",
    )
    if (result.exitCode != 0) throw GitCommandException("git diff $base $target failed with exit code ${result.exitCode}:\n${result.stderr}")
    if ("detection was skipped" in result.stderr) throw GitCommandException("git skipped rename detection; raise the -l limit:\n${result.stderr}")
    return parseRawDiff(result.stdout)
}

/** A reviewed mapping line: [MOVED] declares a move Git does not detect; [NOT_DERIVED] rejects a pairing Git reports. */
data class PathMapping(val kind: Kind, val upstreamPath: String, val forkPath: String) {
    enum class Kind(val keyword: String) { MOVED("moved"), NOT_DERIVED("not-derived") }
}

/**
 * Parses the reviewed mapping file: `moved <upstream path> -> <fork path>` or `not-derived <upstream path> -> <fork path>`,
 * `#` lines are comments. Each line needs a reason in a comment above it.
 */
fun parsePathMappings(text: String): List<PathMapping> =
    text.split('\n').map { it.removeSuffix("\r") }.filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
        val kind = PathMapping.Kind.entries.firstOrNull { line.startsWith(it.keyword + " ") }
            ?: throw IllegalArgumentException("Mapping line must start with 'moved ' or 'not-derived ': '$line'")
        val rest = line.removePrefix(kind.keyword + " ")
        val parts = rest.split(" -> ")
        require(parts.size == 2 && parts.all { it.isNotEmpty() }) { "Mapping line must be '<kind> <upstream path> -> <fork path>': '$line'" }
        PathMapping(kind, parts[0], parts[1])
    }

/**
 * True when a symbolic link at [linkPath] with [target] stays inside the checkout: a relative target that never
 * climbs above the repository root. The target is resolved as text only; nothing on disk is followed.
 */
fun symlinkStaysInsideCheckout(linkPath: String, target: String): Boolean {
    if (target.startsWith("/") || target.startsWith("\\") || Regex("^[A-Za-z]:").containsMatchIn(target)) return false
    val stack = ArrayDeque(linkPath.split('/').dropLast(1))
    for (part in target.replace('\\', '/').split('/')) {
        when (part) {
            "", "." -> Unit
            ".." -> if (stack.isEmpty()) return false else stack.removeLast()
            else -> stack.addLast(part)
        }
    }
    return true
}

/**
 * What the history-aware check reads from Git: the upstream tree, the changes since it (with rename and copy
 * detection) and the current tree, all as Git objects; nothing in the working tree is read or followed.
 */
class UpstreamHistory(
    val upstreamEntries: List<TreeEntry>,
    val changes: List<RawChange>,
    val currentEntries: List<TreeEntry>,
    private val blobReader: (String) -> ByteArray,
) {
    fun blobText(sha: String): String = blobReader(sha).toString(Charsets.UTF_8)

    companion object {
        /** Reads the history of [git] from [base] to [target]; fails clearly when [base] is missing. */
        fun read(git: GitRepository, base: String = UPSTREAM_SNAPSHOT_COMMIT, target: String = "HEAD", expectedTree: String = UPSTREAM_SNAPSHOT_TREE): UpstreamHistory {
            requireUpstreamHistory(git, base, expectedTree)
            return UpstreamHistory(gitTreeEntries(git, base), diffWithRenamesAndCopies(git, base, target), gitTreeEntries(git, target)) { git.blob(it) }
        }
    }
}

/**
 * Problems only history can show, beyond [upstreamChangeNoticeProblems]:
 *  - a renamed or copied upstream file (Git `R`/`C`, any similarity) or a reviewed `moved` mapping whose new file
 *    lacks a notice naming its upstream path;
 *  - a mode change (e.g. made executable) without a notice;
 *  - an upstream regular file replaced by a symbolic link; a changed upstream symbolic link not listed in NOTICE;
 *    an upstream symbolic link replaced by a regular file without a notice;
 *  - any tracked symbolic link whose target leaves the checkout;
 *  - a stale or malformed reviewed mapping.
 * Content changes at the same path are the offline check's job and are not repeated here.
 */
fun upstreamHistoryProblems(history: UpstreamHistory, noticeText: String, mappings: List<PathMapping>): List<ChangeNoticeProblem> {
    val listed = filesListedWithoutInlineNotice(noticeText)
    val upstreamPaths = history.upstreamEntries.associateBy { it.path }
    val current = history.currentEntries.associateBy { it.path }
    val notDerived = mappings.filter { it.kind == PathMapping.Kind.NOT_DERIVED }.map { it.upstreamPath to it.forkPath }.toSet()
    val problems = mutableListOf<ChangeNoticeProblem>()
    val gitPairs = mutableSetOf<Pair<String, String>>()

    fun requireDerivedNotice(upstreamPath: String, forkPath: String, how: String) {
        val entry = current[forkPath]
        when {
            entry == null -> problems += ChangeNoticeProblem(forkPath, "$how '$upstreamPath', but it is not in the current tree")
            entry.mode == SYMLINK_MODE -> problems += ChangeNoticeProblem(forkPath, "$how '$upstreamPath' and is a symbolic link, which cannot carry a notice")
            else -> changedFileProblem(forkPath, history.blobText(entry.blob), false, "$how '$upstreamPath'", naming = upstreamPath)?.let { problems += it }
        }
    }

    for (change in history.changes) {
        when (change.status) {
            'R', 'C' -> {
                gitPairs += change.srcPath to change.dstPath
                if ((change.srcPath to change.dstPath) in notDerived) continue
                val how = if (change.status == 'R') "was renamed (${change.score}% similar) from" else "was copied (${change.score}% similar) from"
                requireDerivedNotice(change.srcPath, change.dstPath, how)
            }
            'T' -> when {
                change.dstMode == SYMLINK_MODE ->
                    problems += ChangeNoticeProblem(change.srcPath, "an upstream regular file was replaced by a symbolic link; it must stay a regular file")
                change.srcMode == SYMLINK_MODE ->
                    changedFileProblem(change.dstPath, history.blobText(change.dstBlob), false, "replaced an upstream symbolic link with a regular file")
                        ?.let { problems += it }
            }
            'M' -> when {
                change.srcMode == SYMLINK_MODE && change.dstMode == SYMLINK_MODE ->
                    problems += ChangeNoticeProblem(change.srcPath, "an upstream symbolic link changed its target; a link cannot carry a notice, so restore it or delete it")
                change.srcMode != change.dstMode ->
                    changedFileProblem(change.dstPath, history.blobText(change.dstBlob), change.dstPath in listed, "changed mode from ${change.srcMode} to ${change.dstMode}")
                        ?.let { problems += it }
            }
        }
    }

    for (mapping in mappings) {
        when (mapping.kind) {
            PathMapping.Kind.MOVED -> when {
                mapping.upstreamPath !in upstreamPaths -> problems += ChangeNoticeProblem(mapping.upstreamPath, "the reviewed mapping names it, but it is not an upstream path (stale mapping)")
                mapping.forkPath !in current -> problems += ChangeNoticeProblem(mapping.forkPath, "the reviewed mapping names it, but it is not in the current tree (stale mapping)")
                (mapping.upstreamPath to mapping.forkPath) !in gitPairs -> requireDerivedNotice(mapping.upstreamPath, mapping.forkPath, "was moved (reviewed mapping) from")
            }
            PathMapping.Kind.NOT_DERIVED -> if ((mapping.upstreamPath to mapping.forkPath) !in gitPairs) {
                problems += ChangeNoticeProblem(mapping.forkPath, "the reviewed not-derived mapping from '${mapping.upstreamPath}' is stale: Git no longer pairs these paths")
            }
        }
    }

    history.currentEntries.filter { it.mode == SYMLINK_MODE }.forEach { link ->
        val target = history.blobText(link.blob)
        if (!symlinkStaysInsideCheckout(link.path, target)) problems += ChangeNoticeProblem(link.path, "is a symbolic link to '$target', outside the checkout")
    }
    return problems
}
