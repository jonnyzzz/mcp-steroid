# Bundled licenses

This directory aggregates the licensing material of every third-party
component shipped inside the devrig distribution. Files
also exist in each component's own folder; this index is the
operator-facing single point of reference.

## Components

| Component | License location |
|---|---|
| 7-Zip (NSIS-capable Unix builds)     | `seven-zip/License.txt`        |
| MCP Steroid (devrig + IDE plugin) | `mcp-steroid/EULA`, `mcp-steroid/NOTICE`, `mcp-steroid/LICENSE` |

## License summaries

* **7-Zip** — LGPL v2.1 or later, with unRAR restriction (we don't
  ship the RAR codec). Upstream: https://www.7-zip.org/license.txt.
* **MCP Steroid** — binaries: see `mcp-steroid/EULA`. MCP Steroid is a
  fork of the JetBrains/mcp-steroid repository
  (https://github.com/JetBrains/mcp-steroid), licensed under the Apache
  License 2.0 (`mcp-steroid/LICENSE`); the attribution notices are in
  `mcp-steroid/NOTICE`.

## Dependencies that are not bundled

* **IntelliJ Platform** — from the JetBrains/intellij-community
  repository (https://github.com/JetBrains/intellij-community), licensed
  under the Apache License 2.0 (the same text as `mcp-steroid/LICENSE`).
  The MCP Steroid plugin is built against the IntelliJ Platform APIs and
  runs inside a JetBrains IDE; a few files ported from IntelliJ IDEA keep
  their original copyright headers. See `mcp-steroid/NOTICE`.
* **IDEs downloaded by devrig** — devrig can download IDEs to run the
  MCP Steroid plugin in: IntelliJ IDEA, PyCharm and other JetBrains IDEs,
  and Android Studio. IntelliJ IDEA and PyCharm builds published as
  releases of JetBrains/intellij-community are covered by its Apache 2.0
  license; the other IDEs come from their vendors and are covered by
  their vendors' licenses. They are downloaded at run time and are not
  part of this package.

## Java runtime

The devrig zip itself does not contain a Java runtime. The install
scripts (`install.sh`, `install.ps1`) download a Java runtime together
with devrig, check its SHA-256, and run devrig on it. Which runtime
each platform gets (vendor and version) is decided by the installer
generator, the `:installer-gen` module of
https://github.com/jonnyzzz/mcp-steroid, and written into the scripts.

The runtime is unpacked unchanged under `~/.mcp-steroid/binaries/`, so
its own license files (its `LICENSE`, `legal/` folder and third-party
notices) stay with it.

When devrig is run straight from this zip instead, it uses the Java
runtime in `DEVRIG_JAVA_HOME`, then `JAVA_HOME`, then `java` on the
`PATH`.
