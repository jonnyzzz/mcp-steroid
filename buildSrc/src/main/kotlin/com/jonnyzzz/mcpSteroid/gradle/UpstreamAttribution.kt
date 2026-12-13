/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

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

/**
 * Fails the build when the NOTICE text shipped in a distribution no longer names the upstream
 * repository and the IntelliJ Platform repository. [where] names the distribution in the error.
 */
fun checkBundledNotice(noticeText: String, where: String) {
    for (url in listOf(UPSTREAM_REPOSITORY_URL, INTELLIJ_COMMUNITY_REPOSITORY_URL)) {
        check(url in noticeText) { "The NOTICE bundled in $where must name $url" }
    }
}
