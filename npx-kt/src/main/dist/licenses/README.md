<!-- Modified by the fork maintainers in 2026: add the attribution to JetBrains/mcp-steroid; use JetBrains product names consistently; ship one NOTICE and name the intellij-community dependency; call the project a fork of JetBrains/mcp-steroid; describe the IntelliJ Platform use. -->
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

## IntelliJ Platform and IDEs

* **IntelliJ Platform** — https://github.com/JetBrains/intellij-community.
  The MCP Steroid plugin uses IntelliJ Platform APIs. The plugin and
  devrig include a modified Kotlin port of `VersionComparatorUtil` from
  that repository; it keeps its original copyright header and is
  credited in `mcp-steroid/NOTICE`. The IDE itself is supplied separately
  and is subject to the terms accompanying the selected build.
* **IDEs downloaded by devrig** — devrig can download an IDE for the
  plugin to run in. A downloaded IDE is not part of this package and is
  subject to the terms accompanying the selected build.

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
