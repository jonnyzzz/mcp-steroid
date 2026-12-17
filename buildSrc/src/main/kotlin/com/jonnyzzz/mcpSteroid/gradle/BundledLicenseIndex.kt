/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

private val licenseIndexRow = Regex("""^\| (both|devrig|plugin) \| (\S+) \| (.+) \| (.+) \|$""")
private val packagedFilename = Regex("""`([\w.+-]+)`(?: \(([\w.+-]+)\))?""")

/** Compare the reviewed inventory with the dependencies in the actual distribution. */
fun checkBundledLicenseIndex(
    index: String,
    archive: String,
    version: String,
    files: Collection<String>,
    unversionedJarVersions: Map<String, String> = emptyMap(),
) {
    require(archive == "plugin" || archive == "devrig") { "Unknown archive: $archive" }

    val documented = mutableSetOf<String>()
    for (line in index.lineSequence()) {
        val row = licenseIndexRow.matchEntire(line) ?: continue
        val (product, directory, filenames, evidence) = row.destructured
        if (product != "both" && product != archive) continue

        val names = filenames.split(", ").map { filename ->
            requireNotNull(packagedFilename.matchEntire(filename)) {
                "Invalid filename in ${archive} license index: $filename"
            }.destructured.let { (name, declaredVersion) ->
                if (declaredVersion.isEmpty()) name else "$name ($declaredVersion)"
            }
        }
        check(evidence.isNotBlank()) { "Missing license evidence for $archive/$directory: $filenames" }
        for (name in names) {
            check(documented.add("$directory/$name")) { "Duplicate license entry for $archive/$directory/$name" }
        }
    }

    val actual = files.map { it.removeSuffix(":X") }.filter { path ->
        when {
            path.startsWith("7z/") || path.startsWith("ocr-tesseract/native/") ||
                path.startsWith("ocr-tesseract/tessdata/") -> true
            path.endsWith("-$version.jar") || path.endsWith("-$version-classpath.jar") -> false
            else -> path.endsWith(".jar")
        }
    }.map { path ->
        unversionedJarVersions[path]?.let { "$path ($it)" } ?: path
    }.toSet()
    val missing = (actual - documented).sorted()
    val stale = (documented - actual).sorted()
    check(missing.isEmpty() && stale.isEmpty()) {
        "$archive license index mismatch. Missing entries: $missing. Stale entries: $stale"
    }
}
