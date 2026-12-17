# Brand use and attribution

Eugene Petrenko maintains this fork of [JetBrains/mcp-steroid](https://github.com/JetBrains/mcp-steroid).
The upstream source is licensed under the Apache License, Version 2.0. This fork is not affiliated with,
sponsored by, or endorsed by JetBrains. See [LICENSE](../LICENSE) and [NOTICE](../NOTICE) for licensing
and attribution. The [upstream provenance record](upstream-provenance.md) records the Git and GitHub
evidence for the fork relationship.

## Review of active copy and assets

| Surface | Finding |
|---|---|
| Product and API names | Use JetBrains, IntelliJ IDEA, IntelliJ Platform, PyCharm, WebStorm, GoLand, Rider, CLion, PhpStorm, RubyMine, DataGrip and RustRover as spelled here. Use “JetBrains IDEs” for that vendor's family and “IntelliJ-based IDEs” for mixed lists that include Google's Android Studio. The running IDE in generic instructions is “the IDE.” [JetBrains Brand Guidelines](https://www.jetbrains.com/company/brand/) |
| devrig and MCP output | `devrig` and MCP Steroid are the project names. `devrig --version` carries the fork notice after the version, and `--json` returns the notice in a single object. `devrig mcp` reserves stdout for protocol messages. Keep machine identifiers, including `idea-community`, `/npx/v1/` and IDE-supplied names and build codes. [CLI contract](devrig-cli-contract.md) |
| Plugin and custom feed | The plugin is named MCP Steroid, with unchanged ID `com.jonnyzzz.mcp-steroid`. The plugin descriptor and generated update feed give the same attribution, upstream link and disclaimer. `updatePlugins.xml` is the fork site's custom feed. [Plugin descriptor](../ij-plugin/src/main/resources/META-INF/plugin.xml) |
| Support and distribution links | Issues, community links and sponsorship refer to support for this fork. The JetBrains Marketplace link identifies the public listing numbered 30019. Before updating the listing, confirm authorization for that listing and channel. GitHub parentage supplies evidence of source provenance. [Marketplace listing](https://plugins.jetbrains.com/plugin/30019-mcp-steroid) |
| Demos and screenshots | Active demos summarize v0.92.0 without the historical support claim. The archived release page keeps its published wording. Demo thumbnails come from YouTube and describe use of the IDE. The shipped `static/graphics/` screenshots are outside the inspected templates' active image references. For new visuals showing an IDE UI, review that use against the vendor's guidelines. [Demos](../website/layouts/_default/demos.html), [v0.92.0 page](../website/content/releases/0.92.0.md) |
| Icons and diagrams | The plugin's light and dark icons and the favicon use the project's lightning graphic. The devrig bridge diagram labels IntelliJ IDEA and PyCharm as example destinations and uses typography to identify both IDEs. The site uses JetBrains Mono as a web font. [Plugin icons](../ij-plugin/src/main/resources/META-INF/), [Bridge diagram](../website/static/devrig-bridge.svg) |
| Social previews | Open Graph and Twitter use the lightning graphic and the bridge diagram in `og-devrig.png` (2400 × 1260). The card still shows the historical hostname and a non-affiliation line. The canonical metadata uses `devrig.dev`. `og-image.png` and `og-image.svg` are inactive. [Active preview](../website/static/og-devrig.png) |

## Exceptions recorded in the source

Preserve the inherited copyright and attribution blocks, the legal definition in EULA, and quotations
and titles of published material. Preserve case-sensitive identifiers, filenames, URLs and product values
supplied by the IDE or a protocol. The pinned source evidence is independent of permission to use a
vendor's brand assets or publish to a distribution channel.

The [local release preview](../website/CLAUDE.md#preview-a-release-with-local-archives) validates rendered
copy, website assets and the feed. Its focused examples exercise correct attribution and mixed IDE naming,
a missing upstream link, a mixed list with the wrong vendor label and an active support claim.
