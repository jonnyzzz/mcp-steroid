/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.websitegen

import com.jonnyzzz.mcpSteroid.installer.ALL_PLATFORMS
import com.jonnyzzz.mcpSteroid.installer.DevrigEntry
import com.jonnyzzz.mcpSteroid.installer.JdkScriptEntry
import com.jonnyzzz.mcpSteroid.installer.writeInstallerScripts
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.ZipFile
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun main(args: Array<String>) {
    val (repo, website, pluginZip, devrigZip) = args.map(Path::of)
    require(!website.toRealPath().startsWith(repo.toRealPath())) { "Keep the fixture site outside the source checkout" }
    val version = Files.readString(repo.resolve("VERSION")).trim()
    val out = website.resolve("build/generated-static")
    val release = "https://github.com/jonnyzzz/mcp-steroid/releases/download/v$version"
    val pluginUrl = "$release/${pluginZip.fileName}"
    val devrigUrl = "$release/${devrigZip.fileName}"
    val assets = listOf(pluginZip.fileName.toString(), devrigZip.fileName.toString(), "EULA", "NOTICE", "LICENSE")
    val metadata = buildJsonObject {
        put("tag_name", "v$version")
        put("assets", buildJsonArray {
            assets.forEach { name ->
                add(buildJsonObject {
                    put("name", name)
                    put("browser_download_url", "$release/$name")
                })
            }
        })
    }.toString()

    val resolvedPluginUrl = resolveReleaseZipUrl(version) { url ->
        check(url.endsWith("/releases/tags/v$version")) { "Unexpected metadata request: $url" }
        metadata
    }
    writeWebsiteArtifacts(version, out, resolvedPluginUrl, null) { url ->
        check(url == pluginUrl) { "Unexpected plugin URL: $url" }
        Files.readAllBytes(pluginZip)
    }

    val dist = devrigZip.fileName.toString().removeSuffix(".zip")
    require(dist.startsWith("devrig-$version.") || dist.startsWith("devrig-$version-")) {
        "Preview CLI ZIP must match VERSION $version"
    }
    val posix = "$dist/bin/devrig"
    val windows = "$dist/bin/devrig.bat"
    ZipFile(devrigZip.toFile()).use {
        check(it.getEntry(posix) != null && it.getEntry(windows) != null) { "Missing devrig launchers in $devrigZip" }
    }
    val digest = MessageDigest.getInstance("SHA-256")
    Files.newInputStream(devrigZip).use { input ->
        val buffer = ByteArray(64 * 1024)
        var size = input.read(buffer)
        while (size != -1) {
            digest.update(buffer, 0, size)
            size = input.read(buffer)
        }
    }
    val sha256 = HexFormat.of().formatHex(digest.digest())
    val jdkFixtures = ALL_PLATFORMS.associateWith { platform ->
        val format = if (platform.startsWith("windows-")) "zip" else "tar.gz"
        JdkScriptEntry("https://example.invalid/jdk-$platform.$format", "0".repeat(64), format, "jdk", "25-preview")
    }
    writeInstallerScripts(out, jdkFixtures, DevrigEntry(devrigUrl, sha256, posix, windows), version)

    for (name in listOf("LICENSE", "NOTICE", "EULA")) {
        Files.copy(repo.resolve(name), out.resolve(name))
    }
    val downloads = assets.joinToString("\n") { "- [$it]($release/$it)" }
    Files.writeString(
        website.resolve("content/releases/$version.md"),
        "---\ntitle: \"v$version\"\ndate: 2026-12-14\n---\n\nLocal preview using fixture release metadata.\n\n$downloads\n",
    )
}
