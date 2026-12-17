/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.MessageDigest

/**
 * The JetBrains/mcp-steroid commit this fork started from. Files that existed there and differ now must
 * carry a change notice (Apache 2.0 §4(b)). docs/upstream-provenance.md records how it was pinned.
 */
const val UPSTREAM_SNAPSHOT_COMMIT = "1c71281651238ddff5b19e11c00ebf0dafe05f93"

/** The Git tree of [UPSTREAM_SNAPSHOT_COMMIT]. */
const val UPSTREAM_SNAPSHOT_TREE = "51c0527f2026abd629178053f0a0591d20b89701"

/** Regular files (modes 100644 and 100755) in [UPSTREAM_SNAPSHOT_TREE]; its 7 symbolic links are not counted. */
const val UPSTREAM_SNAPSHOT_REGULAR_FILE_COUNT = 1445

/** The manifest of [UPSTREAM_SNAPSHOT_TREE], relative to the repository root. */
const val UPSTREAM_SNAPSHOT_MANIFEST_PATH = "buildSrc/src/test/resources/upstream-snapshot-files.txt"

/**
 * SHA-256 of the manifest's Git blob bytes (LF line ends), as recorded in docs/upstream-provenance.md. Any
 * edit to the manifest, including a changed blob, a dropped, duplicated or substituted record, changes it.
 */
const val UPSTREAM_SNAPSHOT_MANIFEST_SHA256 = "272fe2dc76775c3a4775641d86148f8ba1993e58df0c3d28fbf9f5ba944d138b"

/** Every change notice starts with this text; see CONTRIBUTING.md for the comment form per file type. */
const val CHANGE_NOTICE_MARKER = "Modified by the fork maintainers"

/** The NOTICE heading that lists changed files which cannot hold an inline notice, such as `VERSION`. */
const val FILES_WITHOUT_INLINE_NOTICE_HEADING = "Files changed without an inline notice"

/**
 * The repository root above [start]: buildSrc has its own settings.gradle.kts, so the root is the first
 * directory up that holds both settings.gradle.kts and buildSrc/.
 */
fun findRepositoryRoot(start: File = File(".")): File {
    var dir: File? = start.canonicalFile
    while (dir != null && !(File(dir, "settings.gradle.kts").isFile && File(dir, "buildSrc").isDirectory)) dir = dir.parentFile
    return dir ?: error("No directory with settings.gradle.kts and buildSrc/ above ${start.canonicalPath}")
}

/** One `<git blob SHA-1> <path>` record of the upstream snapshot manifest. */
data class ManifestRecord(val blob: String, val path: String)

/** A file that breaks the change-notice rules, and why. */
data class ChangeNoticeProblem(val path: String, val reason: String) {
    override fun toString(): String = "$path: $reason"
}

private val MANIFEST_LINE = Regex("^([0-9a-f]{40}) (.+)$")

/**
 * Parses the manifest text into its records, in file order. `#` lines and blank lines are comments; a
 * trailing CR (a CRLF checkout of the manifest) is dropped. Paths are kept byte-for-byte, spaces included.
 * Fails on a line that is not `<40 lowercase hex> <path>`.
 */
fun parseUpstreamManifestRecords(text: String): List<ManifestRecord> =
    text.split('\n')
        .map { it.removeSuffix("\r") }
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .map { line ->
            val match = MANIFEST_LINE.matchEntire(line) ?: throw IllegalArgumentException("Malformed manifest line: '$line'")
            ManifestRecord(match.groupValues[1], match.groupValues[2])
        }

/** Problems a manifest has on its own: duplicate paths. */
fun manifestRecordProblems(records: List<ManifestRecord>): List<String> =
    records.groupingBy { it.path }.eachCount().filterValues { it > 1 }.keys.sorted()
        .map { "the manifest lists '$it' more than once" }

/**
 * Compares the manifest records with the regular files of an upstream tree ([tree]: path to blob SHA-1).
 * Reports duplicate, missing and extra records and records whose blob differs, so a record whose path was
 * swapped for another shows up even when the total count is unchanged.
 */
fun manifestTreeProblems(records: List<ManifestRecord>, tree: Map<String, String>): List<String> {
    val problems = manifestRecordProblems(records).toMutableList()
    val byPath = records.associate { it.path to it.blob }
    (tree.keys - byPath.keys).sorted().forEach { problems += "the manifest has no record for upstream file '$it'" }
    (byPath.keys - tree.keys).sorted().forEach { problems += "the manifest lists '$it', which is not a regular file of the upstream tree" }
    byPath.filter { (path, blob) -> path in tree && tree.getValue(path) != blob }.keys.sorted().forEach {
        problems += "the manifest records blob ${byPath.getValue(it)} for '$it', the upstream tree has ${tree.getValue(it)}"
    }
    return problems
}

/** Parses the manifest into path to blob SHA-1; fails on malformed lines and duplicate paths. */
fun parseUpstreamManifest(text: String): Map<String, String> {
    val records = parseUpstreamManifestRecords(text)
    val problems = manifestRecordProblems(records)
    require(problems.isEmpty()) { problems.joinToString("\n") }
    return records.associate { it.path to it.blob }
}

/** The SHA-1 git uses for a blob with these bytes (`git hash-object`). */
fun gitBlobSha1(bytes: ByteArray): String = hexDigest("SHA-1", "blob ${bytes.size}\u0000".toByteArray(Charsets.US_ASCII), bytes)

/** Hex SHA-256 of [bytes]. */
fun sha256Hex(bytes: ByteArray): String = hexDigest("SHA-256", bytes)

private fun hexDigest(algorithm: String, vararg parts: ByteArray): String {
    val digest = MessageDigest.getInstance(algorithm)
    parts.forEach { digest.update(it) }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** [bytes] with every CRLF turned into LF: the Git form of a file checked out with CRLF line ends. */
fun crlfToLf(bytes: ByteArray): ByteArray =
    String(bytes, Charsets.ISO_8859_1).replace("\r\n", "\n").toByteArray(Charsets.ISO_8859_1)

/**
 * The paths listed as `- <path> (<reason>)` under [FILES_WITHOUT_INLINE_NOTICE_HEADING] in the NOTICE text,
 * up to the next separator line. The path runs to ` (` so it may contain spaces.
 */
fun filesListedWithoutInlineNotice(noticeText: String): Set<String> {
    val lines = noticeText.lines()
    val start = lines.indexOfFirst { it.trim() == FILES_WITHOUT_INLINE_NOTICE_HEADING }
    if (start < 0) return emptySet()
    return lines.drop(start + 1)
        .takeWhile { !it.startsWith("-----") }
        .map { it.trim() }
        .filter { it.startsWith("- ") }
        .map { it.removePrefix("- ").substringBefore(" (").trim() }
        .toSet()
}

/**
 * How a changed upstream file of a given type carries its notice. CONTRIBUTING.md documents the same table.
 * [NONE] types cannot hold a comment; NOTICE lists them under [FILES_WITHOUT_INLINE_NOTICE_HEADING], and
 * only they may be listed there.
 */
enum class ChangeNoticeStyle(val description: String) {
    SLASH("a '// $CHANGE_NOTICE_MARKER in <year>: <what changed>' comment line (or a one-line block comment)"),
    BLOCK("a one-line block comment holding '$CHANGE_NOTICE_MARKER in <year>: <what changed>'"),
    HASH("a '# $CHANGE_NOTICE_MARKER in <year>: <what changed>' comment line"),
    MARKUP("a '<!-- $CHANGE_NOTICE_MARKER in <year>: <what changed> -->' comment line"),
    HUGO_TEMPLATE("a one-line Hugo template comment or '<!-- ... -->' line holding '$CHANGE_NOTICE_MARKER in <year>: <what changed>'"),
    BATCH("a 'REM $CHANGE_NOTICE_MARKER in <year>: <what changed>' line"),
    LEGAL_TEXT("a plain '$CHANGE_NOTICE_MARKER in <year>: <what changed>' line at the end of the file"),
    NONE("no inline notice; list the file under \"$FILES_WITHOUT_INLINE_NOTICE_HEADING\" in NOTICE"),
}

private val SLASH_EXTENSIONS = setOf("kt", "kts", "java", "js", "mjs", "ts", "cs", "go", "cpp", "gradle", "mod")
private val HASH_EXTENSIONS = setOf("sh", "py", "toml", "yml", "yaml", "properties", "tmpl", "sln", "ps1")
private val HASH_NAMES = setOf(
    "Dockerfile", "Makefile", ".gitignore", ".dockerignore", ".editorconfig", ".gitattributes",
    "gradlew", "mvnw", "CMakeLists.txt", "robots.txt",
)
private val MARKUP_EXTENSIONS = setOf("md", "xml", "svg", "csproj")
private val NO_COMMENT_EXTENSIONS = setOf("json", "ndjson", "csv", "txt", "png", "jpg", "jpeg", "gif", "ico", "jar", "zip", "mcp-steroid")
private val NO_COMMENT_NAMES = setOf("VERSION", "CNAME", ".name", "LICENSE")

/**
 * The notice style for a file at [path] (a `/`-separated repository path), or null when no rule covers its
 * type yet: such a file fails the check until a reviewed rule is added here and in CONTRIBUTING.md.
 */
fun changeNoticeStyleOf(path: String): ChangeNoticeStyle? {
    val name = path.substringAfterLast('/')
    val extension = if ('.' in name.drop(1)) name.substringAfterLast('.').lowercase() else ""
    return when {
        name == "NOTICE" || name == "EULA" -> ChangeNoticeStyle.LEGAL_TEXT
        name in HASH_NAMES -> ChangeNoticeStyle.HASH
        name in NO_COMMENT_NAMES -> ChangeNoticeStyle.NONE
        extension in SLASH_EXTENSIONS -> ChangeNoticeStyle.SLASH
        extension == "css" -> ChangeNoticeStyle.BLOCK
        extension in HASH_EXTENSIONS -> ChangeNoticeStyle.HASH
        extension in MARKUP_EXTENSIONS -> ChangeNoticeStyle.MARKUP
        extension == "html" -> ChangeNoticeStyle.HUGO_TEMPLATE
        extension == "cmd" || extension == "bat" -> ChangeNoticeStyle.BATCH
        extension in NO_COMMENT_EXTENSIONS -> ChangeNoticeStyle.NONE
        else -> null
    }
}

private const val NOTICE_BODY = """Modified by the fork maintainers in \d{4}: \S.*?"""
private val SLASH_LINE = Regex("""^\s*//\s*$NOTICE_BODY\s*$""")
private val BLOCK_LINE = Regex("""^\s*/\*\s*$NOTICE_BODY\s*\*/\s*$""")
private val HASH_LINE = Regex("""^\s*#\s*$NOTICE_BODY\s*$""")
private val MARKUP_LINE = Regex("""^\s*<!--\s*$NOTICE_BODY\s*-->\s*$""")
private val HUGO_LINE = Regex("""^\s*\{\{-?\s*/\*\s*$NOTICE_BODY\s*\*/\s*-?}}\s*$""")
private val BATCH_LINE = Regex("""^\s*(?:[Rr][Ee][Mm]\s+|::\s*)$NOTICE_BODY\s*$""")
private val LEGAL_LINE = Regex("""^$NOTICE_BODY\s*$""")

private fun noticeLinePatterns(style: ChangeNoticeStyle): List<Regex> = when (style) {
    ChangeNoticeStyle.SLASH -> listOf(SLASH_LINE, BLOCK_LINE)
    ChangeNoticeStyle.BLOCK -> listOf(BLOCK_LINE)
    ChangeNoticeStyle.HASH -> listOf(HASH_LINE)
    ChangeNoticeStyle.MARKUP -> listOf(MARKUP_LINE)
    ChangeNoticeStyle.HUGO_TEMPLATE -> listOf(HUGO_LINE, MARKUP_LINE)
    ChangeNoticeStyle.BATCH -> listOf(BATCH_LINE)
    ChangeNoticeStyle.LEGAL_TEXT -> listOf(LEGAL_LINE)
    ChangeNoticeStyle.NONE -> emptyList()
}

/**
 * The change-notice lines of [text] for a file at [path]: a complete comment of the file type's own syntax
 * that holds only the marker, a year and a description. Code lines count among the first 30 or the last 5
 * lines; a legal text's notice is one of its last 5 non-blank lines. Lines inside a Markdown code fence and
 * prose that only mentions the marker do not count.
 */
fun changeNoticeLines(path: String, text: String): List<String> {
    val style = changeNoticeStyleOf(path) ?: return emptyList()
    val patterns = noticeLinePatterns(style)
    if (patterns.isEmpty()) return emptyList()
    val lines = text.lines().map { it.removeSuffix("\r") }
    if (style == ChangeNoticeStyle.LEGAL_TEXT) {
        return lines.filter { it.isNotBlank() }.takeLast(5).filter { line -> patterns.any { it.matches(line) } }
    }
    val inFence = BooleanArray(lines.size)
    if (path.endsWith(".md")) {
        var open = false
        lines.forEachIndexed { index, line ->
            val fence = line.trimStart().let { it.startsWith("```") || it.startsWith("~~~") }
            inFence[index] = open || fence
            if (fence) open = !open
        }
    }
    return lines.indices
        .filter { (it < 30 || it >= lines.size - 5) && !inFence[it] }
        .map { lines[it] }
        .filter { line -> patterns.any { it.matches(line) } }
        .distinct()
}

/** True when the file at [path] with [text] has a change-notice line; with [naming], one that also names that upstream path. */
fun hasChangeNotice(path: String, text: String, naming: String? = null): Boolean =
    changeNoticeLines(path, text).any { naming == null || naming in it }

/** What the working-tree check finds at a repository path. It never follows a symbolic link. */
sealed class WorkingTreeEntry {
    object Missing : WorkingTreeEntry()
    /** [at] is the repository path of the link: the file itself or one of its parent directories. */
    data class SymbolicLink(val at: String) : WorkingTreeEntry()
    object NotARegularFile : WorkingTreeEntry()
    class RegularFile(val bytes: ByteArray) : WorkingTreeEntry()
}

/**
 * Read-only view of a checkout rooted at [root]. [isSymbolicLink] is a seam for tests (a Windows account may
 * not create links); the production default asks the file system without following links.
 */
class WorkingTree(
    val root: Path,
    private val isSymbolicLink: (Path) -> Boolean = { Files.isSymbolicLink(it) },
) {
    /**
     * The entry at `/`-separated [path]. Each path component is checked for a symbolic link before it is
     * entered, so a link (to anywhere, inside or outside the checkout) is reported, never followed.
     */
    fun entry(path: String): WorkingTreeEntry {
        var current = root
        val parts = path.split('/')
        parts.forEachIndexed { index, part ->
            current = current.resolve(part)
            if (isSymbolicLink(current)) return WorkingTreeEntry.SymbolicLink(parts.take(index + 1).joinToString("/"))
            if (!Files.exists(current, LinkOption.NOFOLLOW_LINKS)) return WorkingTreeEntry.Missing
        }
        if (!Files.isRegularFile(current, LinkOption.NOFOLLOW_LINKS)) return WorkingTreeEntry.NotARegularFile
        return WorkingTreeEntry.RegularFile(readNoFollow(current))
    }

    private fun readNoFollow(file: Path): ByteArray =
        Files.newByteChannel(file, setOf(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)).use { channel ->
            val buffer = ByteBuffer.allocate(Math.toIntExact(channel.size()))
            while (buffer.hasRemaining() && channel.read(buffer) >= 0) Unit
            buffer.array()
        }
}

/**
 * Upstream files the fork must keep: the root legal files and the files NOTICE credits as ports. Deleting
 * one is a problem rather than an allowed deletion.
 */
val PROTECTED_UPSTREAM_PATHS: Set<String> get() = LEGAL_FILE_NAMES.toSet() + COMPARATOR_PORTS.map { it.forkPath }

/**
 * The offline change-notice check: works without Git history, from the manifest alone. For each upstream
 * file it reads the working tree (never following a link) and reports:
 *  - a changed file without the notice its type needs, or of an unknown type;
 *  - a changed file that cannot hold a comment but is missing from the NOTICE list;
 *  - a NOTICE list entry that is not an upstream file, no longer exists, is unchanged, or can hold an
 *    inline notice (the list is not a bypass);
 *  - an upstream path that is now a symbolic link or passes through one, or is not a regular file;
 *  - a deleted root legal file or credited port.
 * A file counts as unchanged when its bytes, or its bytes with CRLF turned into LF (a Windows checkout),
 * hash to the manifest's blob SHA-1.
 */
fun upstreamChangeNoticeProblems(tree: WorkingTree, manifest: Map<String, String>, noticeText: String): List<ChangeNoticeProblem> {
    val listed = filesListedWithoutInlineNotice(noticeText)
    val problems = mutableListOf<ChangeNoticeProblem>()
    (listed - manifest.keys).sorted().forEach {
        problems += ChangeNoticeProblem(it, "NOTICE lists it under \"$FILES_WITHOUT_INLINE_NOTICE_HEADING\", but it is not a file of upstream $UPSTREAM_SNAPSHOT_COMMIT")
    }
    for ((path, sha) in manifest.toSortedMap()) {
        when (val entry = tree.entry(path)) {
            WorkingTreeEntry.Missing -> {
                if (path in PROTECTED_UPSTREAM_PATHS) problems += ChangeNoticeProblem(path, "was deleted, but the fork must keep it (root legal file or a port credited in NOTICE)")
                if (path in listed) problems += ChangeNoticeProblem(path, "NOTICE lists it, but it no longer exists (stale entry)")
            }
            is WorkingTreeEntry.SymbolicLink -> problems += ChangeNoticeProblem(
                path, "is reached through the symbolic link '${entry.at}'; an upstream regular file must stay a regular file (the check never follows links)"
            )
            WorkingTreeEntry.NotARegularFile -> problems += ChangeNoticeProblem(path, "is no longer a regular file")
            is WorkingTreeEntry.RegularFile -> {
                val bytes = entry.bytes
                val unchanged = gitBlobSha1(bytes) == sha || gitBlobSha1(crlfToLf(bytes)) == sha
                if (unchanged) {
                    if (path in listed) problems += ChangeNoticeProblem(path, "NOTICE lists it, but it is unchanged from upstream (stale entry)")
                } else {
                    changedFileProblem(path, bytes.toString(Charsets.UTF_8), path in listed, "differs from upstream $UPSTREAM_SNAPSHOT_COMMIT")?.let { problems += it }
                }
            }
        }
    }
    return problems
}

/**
 * The problem with a changed upstream file at [path] whose content is [text], or null when it carries the
 * notice its type needs. [listedInNotice] says whether NOTICE lists it; [what] says how it changed. With
 * [naming], the notice must name that upstream path (a renamed, copied or moved file).
 */
fun changedFileProblem(path: String, text: String, listedInNotice: Boolean, what: String, naming: String? = null): ChangeNoticeProblem? {
    val style = changeNoticeStyleOf(path)
        ?: return ChangeNoticeProblem(path, "$what, and no change-notice rule covers this file type; add one to changeNoticeStyleOf and CONTRIBUTING.md")
    return when {
        style == ChangeNoticeStyle.NONE && naming != null ->
            ChangeNoticeProblem(path, "$what, and this file type cannot hold a notice naming '$naming'; keep the upstream path or extend the rules")
        style == ChangeNoticeStyle.NONE ->
            if (listedInNotice) null else ChangeNoticeProblem(path, "$what and cannot hold a comment: ${style.description}")
        listedInNotice ->
            ChangeNoticeProblem(path, "NOTICE lists it, but it can hold an inline notice; add ${style.description} and drop the NOTICE entry")
        hasChangeNotice(path, text, naming) -> null
        naming != null -> ChangeNoticeProblem(path, "$what, but has no change notice naming '$naming' (Apache 2.0 §4(b)); add ${style.description}")
        else -> ChangeNoticeProblem(path, "$what, but has no change notice (Apache 2.0 §4(b)); add ${style.description}")
    }
}
