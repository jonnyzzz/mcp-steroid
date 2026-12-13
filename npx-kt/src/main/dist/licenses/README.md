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
* **MCP Steroid** — binaries: see `mcp-steroid/EULA`. MCP Steroid is
  based on the JetBrains/mcp-steroid repository
  (https://github.com/JetBrains/mcp-steroid), licensed under the Apache
  License 2.0 (`mcp-steroid/LICENSE`); the attribution notices are in
  `mcp-steroid/NOTICE`.

## Dependencies that are not bundled

* **IntelliJ Platform** — from the JetBrains/intellij-community
  repository (https://github.com/JetBrains/intellij-community), licensed
  under the Apache License 2.0 (the same text as `mcp-steroid/LICENSE`).
  The MCP Steroid plugin is built against the IntelliJ Platform APIs and
  runs inside a JetBrains IDE; a few files ported from IntelliJ IDEA keep
  their original copyright headers. devrig can download IntelliJ IDEA and
  PyCharm builds published as releases of that repository; they are
  downloaded at run time and are not part of this package. See
  `mcp-steroid/NOTICE`.

## Java runtime

The devrig zip itself does not contain a Java runtime. The install
scripts (`install.sh`, `install.ps1`) download a Java 25 runtime
together with devrig, check its SHA-256, and run devrig on it:

* **Amazon Corretto 25** — Linux (x64, arm64), macOS (arm64) and
  Windows (x64). Upstream: https://aws.amazon.com/corretto/.
* **Azul Zulu 25** — Windows (arm64). Upstream:
  https://www.azul.com/downloads/.

Both are licensed under the GNU General Public License, version 2, with
the Classpath Exception. The runtime is unpacked unchanged under
`~/.mcp-steroid/binaries/jdk-<os>-<cpu>-<version>-<hash>/`, so its own
license files (`LICENSE`, the `legal/` folder and the third-party
notices) stay with it.

When devrig is run straight from this zip instead, it uses the Java 25
runtime in `DEVRIG_JAVA_HOME`, then `JAVA_HOME`, then `java` on the
`PATH`.
