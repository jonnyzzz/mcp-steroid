<!-- Modified by the fork maintainers in 2026: document the shipped JVM, native and data dependencies and their license evidence. -->
# Bundled licenses

The devrig ZIP ships this index next to the root `EULA`, `NOTICE` and `LICENSE` copies under
`mcp-steroid/`. The standalone plugin ZIP and the `ij-plugin.zip` inside the devrig ZIP carry the
same three root legal files. The tables apply to all three archives.

## MCP Steroid and devrig

The application jars, launchers and nested plugin are built from the same source revision
and carry the distribution's version. Eugene Petrenko maintains this fork of
[JetBrains/mcp-steroid](https://github.com/JetBrains/mcp-steroid). The upstream source is licensed under
the Apache License, Version 2.0. This fork is not affiliated with, sponsored by, or endorsed by
JetBrains. See `mcp-steroid/LICENSE` and `mcp-steroid/NOTICE` for licensing and attribution.

Both products include a Kotlin port of `VersionComparatorUtil` from
[JetBrains/intellij-community](https://github.com/JetBrains/intellij-community), credited in NOTICE.
`VersionComparatorTest` is a test-source port. The plugin also builds against IntelliJ Platform APIs.

## Third-party files in the archives

Paths are relative to the ZIP's top-level directory. The plugin entries apply to the standalone
plugin and the identical nested plugin. Versions are in the filenames, in parentheses after an unversioned JAR, or in the origin
column for native files and language data. The archive checks compare these rows against the actual distribution files.

| Archive | Directory | Packaged filenames | Origin and license evidence |
|---|---|---|---|
| both | lib | `gson-2.10.1.jar` | [Gson](https://github.com/google/gson), Apache-2.0. |
| both | lib | `ktor-events-jvm-3.3.2.jar`, `ktor-http-cio-jvm-3.3.2.jar`, `ktor-http-jvm-3.3.2.jar`, `ktor-io-jvm-3.3.2.jar`, `ktor-network-jvm-3.3.2.jar`, `ktor-serialization-jvm-3.3.2.jar`, `ktor-sse-jvm-3.3.2.jar`, `ktor-utils-jvm-3.3.2.jar`, `ktor-websockets-jvm-3.3.2.jar` | [Ktor](https://github.com/ktorio/ktor), Apache-2.0. |
| both | lib | `okhttp-4.11.0.jar` | [OkHttp](https://github.com/square/okhttp), Apache-2.0. |
| both | lib | `okio-jvm-3.2.0.jar` | [Okio](https://github.com/square/okio), Apache-2.0. |
| both | lib | `posthog-6.4.0.jar`, `posthog-server-2.3.0.jar` | [PostHog JVM SDK](https://github.com/PostHog/posthog-android), MIT. |
| devrig | 7z | `7z.dll`, `7z.exe`, `License.txt` | [7-Zip 23.01 Windows x64 installer](https://www.7-zip.org/a/7z2301-x64.exe), LGPL-2.1-or-later with unRAR and BSD-3-Clause portions in the DLL. See the accompanying `License.txt`. |
| devrig | lib | `commons-codec-1.19.0.jar`, `commons-compress-1.28.0.jar`, `commons-io-2.20.0.jar`, `commons-lang3-3.18.0.jar` | [Apache Commons](https://commons.apache.org/), Apache-2.0, see JAR `META-INF/LICENSE.txt` and `META-INF/NOTICE.txt`. |
| devrig | lib | `clikt-jvm.jar` (4.4.0) | [Clikt 4.4.0](https://github.com/ajalt/clikt/tree/4.4.0), Apache-2.0. |
| devrig | lib | `colormath-jvm.jar` (3.5.0) | [Colormath 3.5.0](https://github.com/ajalt/colormath/tree/3.5.0), Apache-2.0. |
| devrig | lib | `jna-5.14.0.jar` | [JNA](https://github.com/java-native-access/jna), Apache-2.0 or LGPL-2.1-or-later, see JAR `META-INF/LICENSE` and upstream `LICENSE`/ `OTHERS` for native code. |
| devrig | lib | `annotations-23.0.0.jar` | [JetBrains Java annotations](https://github.com/JetBrains/java-annotations), Apache-2.0. |
| devrig | lib | `markdown-jvm-0.7.0.jar` | [JetBrains Markdown](https://github.com/JetBrains/markdown), Apache-2.0. |
| devrig | lib | `kotlinx-io-bytestring-jvm-0.8.0.jar`, `kotlinx-io-core-jvm-0.8.0.jar` | [Kotlin I/O](https://github.com/Kotlin/kotlinx-io), Apache-2.0. |
| devrig | lib | `kotlinx-coroutines-core-jvm-1.10.2.jar`, `kotlinx-coroutines-slf4j-1.10.2.jar` | [Kotlin coroutines](https://github.com/Kotlin/kotlinx.coroutines), Apache-2.0. |
| devrig | lib | `kotlinx-serialization-core-jvm-1.9.0.jar`, `kotlinx-serialization-json-jvm-1.9.0.jar` | [Kotlin serialization](https://github.com/Kotlin/kotlinx.serialization), Apache-2.0. |
| devrig | lib | `kotlin-stdlib-2.3.20.jar`, `kotlin-stdlib-jdk7-2.3.20.jar`, `kotlin-stdlib-jdk8-2.3.20.jar` | [Kotlin](https://github.com/JetBrains/kotlin), Apache-2.0. See Kotlin's `license/` for compiler-bundled third-party code and notices. |
| devrig | lib | `ktor-client-cio-jvm-3.3.2.jar`, `ktor-client-core-jvm-3.3.2.jar`, `ktor-network-tls-jvm-3.3.2.jar`, `ktor-websocket-serialization-jvm-3.3.2.jar` | [Ktor](https://github.com/ktorio/ktor), Apache-2.0. |
| devrig | lib | `logback-classic-1.5.32.jar`, `logback-core-1.5.32.jar` | [Logback](https://logback.qos.ch/license.html), EPL-2.0 or LGPL-2.1. |
| devrig | lib | `mordant-jvm.jar` (2.5.0) | [Mordant 2.5.0](https://github.com/ajalt/mordant/tree/2.5.0), Apache-2.0. |
| devrig | lib | `slf4j-api-2.0.17.jar` | [SLF4J](https://www.slf4j.org/license.html), MIT, see JAR `META-INF/LICENSE.txt`. |
| devrig | lib | `xz-1.10.jar` | [XZ for Java](https://tukaani.org/xz/java.html), 0BSD for 1.10. |
| devrig | lib | `fastutil-core-8.5.12.jar` | [fastutil](https://github.com/vigna/fastutil), Apache-2.0. |
| plugin | kotlinc | `annotations-13.0.jar` | [JetBrains Java annotations](https://github.com/JetBrains/java-annotations), Apache-2.0. |
| plugin | kotlinc | `kotlinx-coroutines-core-jvm-1.8.0.jar` | [Kotlin coroutines](https://github.com/Kotlin/kotlinx.coroutines), Apache-2.0. |
| plugin | kotlinc | `kotlin-build-tools-api-2.4.20-RC-197.jar`, `kotlin-build-tools-cri-impl-2.4.20-RC-197.jar`, `kotlin-build-tools-impl-2.4.20-RC-197.jar`, `kotlin-compiler-embeddable-2.4.20-RC-197.jar`, `kotlin-daemon-embeddable-2.4.20-RC-197.jar`, `kotlin-reflect-1.6.10.jar`, `kotlin-script-runtime-2.4.20-RC-197.jar`, `kotlin-stdlib-2.4.20-RC-197.jar`, `kotlin-tooling-core-2.4.20-RC-197.jar` | [Kotlin](https://github.com/JetBrains/kotlin), Apache-2.0. See Kotlin's `license/` for compiler-bundled third-party code and notices. |
| plugin | lib | `jansi-2.4.2.jar` | [Jansi](https://github.com/fusesource/jansi), Apache-2.0, includes platform native libraries. |
| plugin | lib | `kotlin-build-tools-api-2.4.20-RC-197.jar` | [Kotlin](https://github.com/JetBrains/kotlin), Apache-2.0. See Kotlin's `license/` for compiler-bundled third-party code and notices. |
| plugin | lib | `ktor-server-cio-jvm-3.3.2.jar`, `ktor-server-core-jvm-3.3.2.jar`, `ktor-server-sse-jvm-3.3.2.jar` | [Ktor](https://github.com/ktorio/ktor), Apache-2.0. |
| plugin | lib | `config-1.4.5.jar` | [Lightbend Config](https://github.com/lightbend/config), Apache-2.0. |
| plugin | ocr-tesseract/lib | `commons-io-2.21.0.jar`, `commons-logging-1.3.5.jar` | [Apache Commons](https://commons.apache.org/), Apache-2.0, see JAR `META-INF/LICENSE.txt` and `META-INF/NOTICE.txt`. |
| plugin | ocr-tesseract/lib | `jbig2-imageio-3.0.4.jar` | [Apache PDFBox JBIG2](https://github.com/apache/pdfbox-jbig2), Apache-2.0, see JAR `META-INF/LICENSE` and `META-INF/NOTICE`. |
| plugin | ocr-tesseract/lib | `fontbox-3.0.6.jar`, `pdfbox-3.0.6.jar`, `pdfbox-debugger-3.0.6.jar`, `pdfbox-io-3.0.6.jar`, `pdfbox-tools-3.0.6.jar` | [Apache PDFBox](https://pdfbox.apache.org/), Apache-2.0, see JAR `META-INF/LICENSE` and `META-INF/NOTICE`. |
| plugin | ocr-tesseract/lib | `bcpkix-jdk18on-1.82.jar`, `bcprov-jdk18on-1.82.jar`, `bcutil-jdk18on-1.82.jar` | [Bouncy Castle Java](https://www.bouncycastle.org/licence.html), Bouncy Castle license (MIT-style). |
| plugin | ocr-tesseract/lib | `jai-imageio-core-1.4.0.jar` | [JAI Image I/O Core](https://github.com/jai-imageio/jai-imageio-core), BSD-3-Clause and upstream terms, see JAR `META-INF/LICENSE` and `META-INF/NOTICE`. |
| plugin | ocr-tesseract/lib | `jboss-logging-3.1.4.GA.jar` | [JBoss Logging](https://github.com/jboss-logging/jboss-logging), Apache-2.0, see JAR `META-INF/LICENSE.txt`. |
| plugin | ocr-tesseract/lib | `jboss-vfs-3.2.17.Final.jar` | [JBoss VFS](https://github.com/jbossas/jboss-vfs), Apache-2.0. See the embedded Maven POM. |
| plugin | ocr-tesseract/lib | `jna-5.18.1.jar` | [JNA](https://github.com/java-native-access/jna), Apache-2.0 or LGPL-2.1-or-later, see JAR `META-INF/LICENSE` and upstream `LICENSE`/ `OTHERS` for native code. |
| plugin | ocr-tesseract/lib | `leptonica-1.85.0-1.5.12-android-arm64.jar`, `leptonica-1.85.0-1.5.12-android-x86_64.jar`, `leptonica-1.85.0-1.5.12-linux-arm64.jar`, `leptonica-1.85.0-1.5.12-linux-x86_64.jar`, `leptonica-1.85.0-1.5.12-macosx-arm64.jar`, `leptonica-1.85.0-1.5.12-macosx-x86_64.jar`, `leptonica-1.85.0-1.5.12-windows-x86_64.jar`, `leptonica-1.85.0-1.5.12.jar`, `leptonica-platform-1.85.0-1.5.12.jar` | [JavaCPP Leptonica preset](https://github.com/bytedeco/javacpp-presets/tree/1.5.12/leptonica), Apache-2.0, GPL-2.0-or-later, or GPL-2.0 with Classpath Exception for the binding, BSD-2-Clause for Leptonica, plus platform runtime terms. |
| plugin | ocr-tesseract/lib | `tesseract-5.5.1-1.5.12-android-arm64.jar`, `tesseract-5.5.1-1.5.12-android-x86_64.jar`, `tesseract-5.5.1-1.5.12-linux-arm64.jar`, `tesseract-5.5.1-1.5.12-linux-x86_64.jar`, `tesseract-5.5.1-1.5.12-macosx-arm64.jar`, `tesseract-5.5.1-1.5.12-macosx-x86_64.jar`, `tesseract-5.5.1-1.5.12-windows-x86_64.jar`, `tesseract-5.5.1-1.5.12.jar`, `tesseract-platform-5.5.1-1.5.12.jar` | [JavaCPP Tesseract preset](https://github.com/bytedeco/javacpp-presets/tree/1.5.12/tesseract), Apache-2.0, GPL-2.0-or-later, or GPL-2.0 with Classpath Exception for the binding, Apache-2.0 for Tesseract. |
| plugin | ocr-tesseract/lib | `javacpp-1.5.12-android-arm64.jar`, `javacpp-1.5.12-android-x86_64.jar`, `javacpp-1.5.12-ios-arm64.jar`, `javacpp-1.5.12-ios-x86_64.jar`, `javacpp-1.5.12-linux-arm64.jar`, `javacpp-1.5.12-linux-ppc64le.jar`, `javacpp-1.5.12-linux-riscv64.jar`, `javacpp-1.5.12-linux-x86_64.jar`, `javacpp-1.5.12-macosx-arm64.jar`, `javacpp-1.5.12-macosx-x86_64.jar`, `javacpp-1.5.12-windows-x86_64.jar`, `javacpp-1.5.12.jar`, `javacpp-platform-1.5.12.jar` | [JavaCPP](https://github.com/bytedeco/javacpp/tree/1.5.12), Apache-2.0, GPL-2.0-or-later, or GPL-2.0 with Classpath Exception, plus bundled platform runtime terms. |
| plugin | ocr-tesseract/lib | `annotations-13.0.jar` | [JetBrains Java annotations](https://github.com/JetBrains/java-annotations), Apache-2.0. |
| plugin | ocr-tesseract/lib | `kotlinx-serialization-core-jvm-1.9.0.jar`, `kotlinx-serialization-json-jvm-1.9.0.jar` | [Kotlin serialization](https://github.com/Kotlin/kotlinx.serialization), Apache-2.0. |
| plugin | ocr-tesseract/lib | `kotlin-stdlib-2.3.20.jar` | [Kotlin](https://github.com/JetBrains/kotlin), Apache-2.0. See Kotlin's `license/` for compiler-bundled third-party code and notices. |
| plugin | ocr-tesseract/lib | `lept4j-1.21.1.jar` | [Lept4J](https://github.com/nguyenq/lept4j), Apache-2.0, with native [Leptonica](https://github.com/DanBloomberg/leptonica) under BSD-2-Clause. |
| plugin | ocr-tesseract/lib | `slf4j-api-2.0.17.jar` | [SLF4J](https://www.slf4j.org/license.html), MIT, see JAR `META-INF/LICENSE.txt`. |
| plugin | ocr-tesseract/lib | `tess4j-5.17.0.jar` | [Tess4J](https://github.com/nguyenq/tess4j), Apache-2.0, includes native Tesseract. |
| plugin | ocr-tesseract/lib | `picocli-4.7.7.jar` | [picocli](https://github.com/remkop/picocli), Apache-2.0. |
| plugin | ocr-tesseract/native | `libomp140.x86_64.dll` | [JavaCPP 1.5.12 Windows x64 preset](https://github.com/bytedeco/javacpp/tree/1.5.12), [LLVM OpenMP runtime](https://github.com/llvm/llvm-project/tree/main/openmp) (Apache-2.0 with LLVM exception), DLL file version 5.0.2014.926. Confirm the applicable notice with the binary supplier. |
| plugin | ocr-tesseract/native | `api-ms-win-core-console-l1-1-0.dll`, `api-ms-win-core-console-l1-2-0.dll`, `api-ms-win-core-datetime-l1-1-0.dll`, `api-ms-win-core-debug-l1-1-0.dll`, `api-ms-win-core-errorhandling-l1-1-0.dll`, `api-ms-win-core-file-l1-1-0.dll`, `api-ms-win-core-file-l1-2-0.dll`, `api-ms-win-core-file-l2-1-0.dll`, `api-ms-win-core-handle-l1-1-0.dll`, `api-ms-win-core-heap-l1-1-0.dll`, `api-ms-win-core-interlocked-l1-1-0.dll`, `api-ms-win-core-libraryloader-l1-1-0.dll`, `api-ms-win-core-localization-l1-2-0.dll`, `api-ms-win-core-memory-l1-1-0.dll`, `api-ms-win-core-namedpipe-l1-1-0.dll`, `api-ms-win-core-processenvironment-l1-1-0.dll`, `api-ms-win-core-processthreads-l1-1-0.dll`, `api-ms-win-core-processthreads-l1-1-1.dll`, `api-ms-win-core-profile-l1-1-0.dll`, `api-ms-win-core-rtlsupport-l1-1-0.dll`, `api-ms-win-core-string-l1-1-0.dll`, `api-ms-win-core-synch-l1-1-0.dll`, `api-ms-win-core-synch-l1-2-0.dll`, `api-ms-win-core-sysinfo-l1-1-0.dll`, `api-ms-win-core-timezone-l1-1-0.dll`, `api-ms-win-core-util-l1-1-0.dll`, `api-ms-win-crt-conio-l1-1-0.dll`, `api-ms-win-crt-convert-l1-1-0.dll`, `api-ms-win-crt-environment-l1-1-0.dll`, `api-ms-win-crt-filesystem-l1-1-0.dll`, `api-ms-win-crt-heap-l1-1-0.dll`, `api-ms-win-crt-locale-l1-1-0.dll`, `api-ms-win-crt-math-l1-1-0.dll`, `api-ms-win-crt-multibyte-l1-1-0.dll`, `api-ms-win-crt-private-l1-1-0.dll`, `api-ms-win-crt-process-l1-1-0.dll`, `api-ms-win-crt-runtime-l1-1-0.dll`, `api-ms-win-crt-stdio-l1-1-0.dll`, `api-ms-win-crt-string-l1-1-0.dll`, `api-ms-win-crt-time-l1-1-0.dll`, `api-ms-win-crt-utility-l1-1-0.dll`, `concrt140.dll`, `msvcp140.dll`, `msvcp140_1.dll`, `msvcp140_2.dll`, `ucrtbase.dll`, `vcomp140.dll`, `vcruntime140.dll`, `vcruntime140_1.dll`, `vcruntime140_threads.dll` | [JavaCPP 1.5.12 Windows x64 preset](https://github.com/bytedeco/javacpp/tree/1.5.12), [Microsoft Visual C++ and Windows CRT redistribution terms](https://learn.microsoft.com/en-us/cpp/windows/redistributing-visual-cpp-files). File versions 14.44.35208.0 and 10.0.26100.3916. |
| plugin | ocr-tesseract/native | `libleptonica1850.dll`, `libleptonica1860.dll` | [Lept4J 1.21.1](https://github.com/nguyenq/lept4j) Windows x64, Leptonica 1.85.0, BSD-2-Clause. The packaged 1860 filename is a second copy of 1850 from the same JAR. |
| plugin | ocr-tesseract/native | `libtesseract551.dll` | [Tess4J 5.17.0](https://github.com/nguyenq/tess4j) Windows x64, Tesseract 5.5.1, Apache-2.0. |
| plugin | ocr-tesseract/tessdata | `eng.traineddata`, `osd.traineddata` | [Tesseract tessdata 4.1.0](https://github.com/tesseract-ocr/tessdata/tree/4.1.0), Apache-2.0. |

The Windows x64 payload is also embedded in the devrig `intellij-downloader` JAR as
`7z/win-x64/{7z.exe,7z.dll,License.txt}`; it includes a shared `7z/License.txt`. The top-level copy in
`7z/` is the same payload. The archive also ships `licenses/seven-zip/License.txt`. Unix 7-Zip
bootstrap binaries are used at build time. For corresponding source see
[7-Zip 23.01 source](https://www.7-zip.org/a/7z2301-src.tar.xz).

The OCR native classifier JARs come from the JavaCPP presets named in the table. They can contain
platform runtimes alongside the JNI bindings. Version-specific upstream records include the
[JavaCPP preset build definitions](https://github.com/bytedeco/javacpp-presets/tree/1.5.12),
the [GCC runtime exception](https://www.gnu.org/licenses/gcc-exception-3.1.html) for the applicable
GCC support libraries, and [MinGW-w64 runtime terms](https://www.mingw-w64.org/about/license/).
See also Kotlin's [compiler license directory](https://github.com/JetBrains/kotlin/tree/master/license)
for bundled JLine, Jansi, and compression code. The Bouncy Castle provider JAR also carries its
license in `org.bouncycastle.LICENSE`. The upstream material and packaged notices are the license
evidence for the individual components. The distribution inventory check compares file coverage. Review the redistribution terms and required
notice delivery for the embedded and native components before release.

## Separately installed software

devrig can download an IDE to run the plugin. Each IDE is subject to the terms accompanying its
selected build. The install scripts also download the platform's Java runtime, validate it by SHA-256
and keep its `LICENSE`, `legal/` directory and other notices in the unpacked runtime under
`~/.mcp-steroid/binaries/`. The scripts generated by `:installer-gen` record the selected runtime.
When run directly from its ZIP, devrig uses `DEVRIG_JAVA_HOME`, then `JAVA_HOME`, then `java` on PATH.
