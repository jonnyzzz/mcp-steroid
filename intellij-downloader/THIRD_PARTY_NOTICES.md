<!-- Modified by the fork maintainers in 2026: document the Windows x64 7-Zip payload and the build-only bootstrap tools. -->
# Third-party notices

## 7-Zip 23.01

Copyright (C) 1999-2023 Igor Pavlov.

The devrig distribution and the `intellij-downloader` JAR ship `7z.exe`, `7z.dll` and
the original `License.txt` from the official
[7-Zip Windows x64 installer](https://www.7-zip.org/a/7z2301-x64.exe). The JAR carries them under
`7z/win-x64/`, with a copy of the license at `7z/License.txt`. The devrig ZIP also includes
`licenses/seven-zip/License.txt`. The license describes LGPL-2.1-or-later, the unRAR restriction and
BSD-3-Clause portions of the DLL. The [corresponding 23.01 source](https://www.7-zip.org/a/7z2301-src.tar.xz)
is published by Igor Pavlov.

The build uses Unix `7zz` or the Windows `7zr.exe` and `7za.exe` bootstrap tools to extract that
Windows payload. They do not ship as part of this distribution. On Unix, runtime 7-Zip discovery
uses a system installation. See the [bundled license index](../npx-kt/src/main/dist/licenses/README.md).
