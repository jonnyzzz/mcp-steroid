# MCP Steroid and devrig upstream provenance

This is the public, factual record of where this repository's code comes from. It separates two kinds of
fact:

- **Immutable facts** come from Git objects: the pinned upstream commit, its tree, its file blobs and their
  hashes. Anyone with a clone that contains the commit can reproduce them from Git objects at any later date.
- **Hosting facts** come from the GitHub REST API: repository IDs, fork relationship, visibility, branch tips
  and pull requests. They describe GitHub's state at the observation time and can change. Refresh them only
  with the read-only API calls below, and append a new dated observation; never edit an earlier one.

GitHub records jonnyzzz/mcp-steroid as a fork of JetBrains/mcp-steroid.

Eugene Petrenko maintains this fork of [JetBrains/mcp-steroid](https://github.com/JetBrains/mcp-steroid). The
upstream source is licensed under the Apache License, Version 2.0.
This fork is not affiliated with, sponsored by, or endorsed by JetBrains.
See [LICENSE](../LICENSE) and [NOTICE](../NOTICE) for licensing and attribution.

## Immutable upstream baseline

The fork started from upstream commit
[`1c71281651238ddff5b19e11c00ebf0dafe05f93`](https://github.com/JetBrains/mcp-steroid/commit/1c71281651238ddff5b19e11c00ebf0dafe05f93).
Every check in this repository pins this commit, not a branch name.

| Git object | Recorded value |
|---|---|
| Commit | `1c71281651238ddff5b19e11c00ebf0dafe05f93` |
| [Tree](https://github.com/JetBrains/mcp-steroid/tree/1c71281651238ddff5b19e11c00ebf0dafe05f93) | `51c0527f2026abd629178053f0a0591d20b89701` |
| Parent commit | `70a9b0a45eb94125304573726b832057e689d41e` |
| Subject | Remove JetBrains incubator badge |
| Author timestamp, UTC | 2026-09-16T11:17:38Z |
| Committer timestamp, UTC | 2026-09-16T11:51:14Z |
| `VERSION` | `0.102` |

Commit, author and observation times are separate events. None of them establishes when, or whether, any
transfer of the project occurred.

### Recorded files

SHA-256 values are over the unmodified Git blob bytes (LF line ends, as Git stores them). A Windows checkout
with CRLF line ends hashes differently; convert CRLF to LF first.

| File | Bytes | Git blob SHA-1 | SHA-256 |
|---|---:|---|---|
| [LICENSE](https://github.com/JetBrains/mcp-steroid/blob/1c71281651238ddff5b19e11c00ebf0dafe05f93/LICENSE) | 10823 | `1ddd756d1a0e8c66663cea5d4f654404fa973176` | `47ef6be3dc709ab17a4e0411b3ee0651864069e13b68ddf61913c0b169d4d69b` |
| [NOTICE](https://github.com/JetBrains/mcp-steroid/blob/1c71281651238ddff5b19e11c00ebf0dafe05f93/NOTICE) | 755 | `4f78a0483cffc85691b3684b8c283367f967a5c1` | `ae087424da756fd43f09d1cd99fb75ec235b6a0ea8145583374414b0b9046faf` |
| [EULA](https://github.com/JetBrains/mcp-steroid/blob/1c71281651238ddff5b19e11c00ebf0dafe05f93/EULA) | 13770 | `e2e7b5930deef8e8ab8e3805cf8a2a5573035100` | `bf998fbd602341ebc23bed58023927d46392cf40e0deff2c585ee3a963d36564` |
| [README.md](https://github.com/JetBrains/mcp-steroid/blob/1c71281651238ddff5b19e11c00ebf0dafe05f93/README.md) | 15287 | `ec8aff63f8f27a560a544fbc9a5460460089dc7f` | `b873054959d5f6cd07be8a778520aec7d46a03a4961adf33c66ab45ce3ed949e` |
| [VERSION](https://github.com/JetBrains/mcp-steroid/blob/1c71281651238ddff5b19e11c00ebf0dafe05f93/VERSION) | 6 | `75f8de1c8bc9fc41b2bd208b3c3bfa8c4fe09f99` | `222c6133c12dfe10e085e58577dc46817f096c8023c5cac8261f3b414745016b` |

The GitHub contents API returned the same blob SHA-1 and byte size for all five files at this commit.

### Tree composition and the snapshot manifest

The upstream tree has 1,452 entries: 1,428 regular non-executable files, 17 regular executable files and 7 symbolic links (Git
modes `100644`, `100755` and `120000`). It has no submodules (mode `160000`).

[`buildSrc/src/test/resources/upstream-snapshot-files.txt`](../buildSrc/src/test/resources/upstream-snapshot-files.txt)
lists every regular file of that tree as a `<blob SHA-1> <path>` record: 1,445 records that match the tree's
regular path and blob set exactly. The file is 161,554 bytes; its SHA-256 is
`272fe2dc76775c3a4775641d86148f8ba1993e58df0c3d28fbf9f5ba944d138b`.

Excluded modes:

- **Symbolic links (`120000`)** are not in the manifest. They are seven agent-guide links:
  `AGENTS.md`, `docs/AGENTS.md`, `ij-plugin/AGENTS.md`, `test-experiments/AGENTS.md` and `website/AGENTS.md`
  point to `CLAUDE.md`; `prompts/CLAUDE.md` and `test-integration/CLAUDE.md` point to `AGENTS.md`. The
  history-aware check covers them from Git objects.
- **Submodules (`160000`)** would be excluded too; the tree has none.

The executable bit is not part of the manifest record; the history-aware check reports mode changes.

## Related upstream: JetBrains/intellij-community

[JetBrains/intellij-community](https://github.com/JetBrains/intellij-community) is a separate repository, not
the upstream of this fork. It matters in three ways:

- The MCP Steroid plugin is built against IntelliJ Platform APIs. The IDE is supplied separately and is
  subject to the terms accompanying the selected build; it is not part of either distribution.
- devrig can download an IDE build for the plugin to run in. A downloaded IDE is not part of this
  distribution either.
- Two files are modified Kotlin ports of IntelliJ IDEA Community Edition sources. Both came into this fork
  with the upstream snapshot; they keep their original JetBrains copyright headers and describe their
  modifications. NOTICE credits them in the retained upstream IntelliJ IDEA block.

| Port in this repository | Source in JetBrains/intellij-community | Ships in |
|---|---|---|
| `mcp-core/src/main/kotlin/com/jonnyzzz/mcpSteroid/util/text/VersionComparatorUtil.kt` | `platform/util-rt/src/com/intellij/util/text/VersionComparatorUtil.java` | the plugin and devrig |
| `mcp-core/src/test/kotlin/com/jonnyzzz/mcpSteroid/util/text/VersionComparatorTest.kt` | `platform/util/testSrc/com/intellij/util/text/VersionComparatorTest.java` | test sources only |

This record does not pin an intellij-community commit for the ports; the upstream snapshot did not record one.

## Observation of 13 December 2026

The maintainer collected these GitHub REST values during 16:45–16:46 UTC. They were queried again
independently during 16:58:05–16:58:24 UTC and 17:13:14–17:13:25 UTC; every value below was identical.

| Field | Upstream | This fork |
|---|---|---|
| Repository | [`JetBrains/mcp-steroid`](https://api.github.com/repos/JetBrains/mcp-steroid) | [`jonnyzzz/mcp-steroid`](https://api.github.com/repos/jonnyzzz/mcp-steroid) |
| GitHub numeric ID | `1142254514` | `1442817341` |
| Created at, UTC | 2026-01-26T06:51:20Z | 2026-11-02T10:24:49Z |
| Visibility | public | public |
| Archived / disabled | false / false | false / false |
| Default branch | `main` | `main` |
| GitHub fork flag | false | true |
| Parent and source | — | both `JetBrains/mcp-steroid`, ID `1142254514` |
| GitHub license detection (SPDX) | Apache-2.0 | Apache-2.0 |
| [`main`](https://api.github.com/repos/JetBrains/mcp-steroid/commits/main) tip | `1c71281651238ddff5b19e11c00ebf0dafe05f93` | `1c71281651238ddff5b19e11c00ebf0dafe05f93` |
| Branches | 119 | 7 |
| Published releases | 12; latest `v0.102`, published 2026-08-07T20:32:22Z | none (no tags) |

The revisions involved at that time:

| Role | Revision |
|---|---|
| Immutable upstream baseline | `1c71281651238ddff5b19e11c00ebf0dafe05f93` (above) |
| Upstream `main` | `1c71281651238ddff5b19e11c00ebf0dafe05f93` |
| Fork `main` | `1c71281651238ddff5b19e11c00ebf0dafe05f93` |
| Base of [pull request 6](https://github.com/jonnyzzz/mcp-steroid/pull/6) (open) | `main` at `1c71281651238ddff5b19e11c00ebf0dafe05f93` |
| Head of pull request 6 | [`bfe38007117cd2f6ae90199caffb61db46aabd5a`](https://github.com/jonnyzzz/mcp-steroid/commit/bfe38007117cd2f6ae90199caffb61db46aabd5a) on `notice-based-on-jetbrains`, `VERSION` `0.128` |

The pull-request head was a proposed change, not a published release. It was 16 commits ahead of the
baseline and 0 behind; it changed 66 paths: 52 modified, 6 added, 8 deleted (the retired `npx/` launcher),
with no renames or copies under `git diff -M -C --find-copies-harder`.

## How the repository checks this record

- `./gradlew :buildSrc:test` checks the snapshot without requiring Git history. The wider build-logic suite
  also includes a live JetBrains product-feed test. `UpstreamProvenanceTest` checks the manifest
  against its pinned SHA-256 and this record's blob IDs; it also proves that an altered blob, a missing or
  duplicate record, or a substituted path (same total count) is detected. `UpstreamChangeNoticeTest` checks
  the change notices; `PackagedLegalFilesTest` checks NOTICE and the packaged legal files.
- `./gradlew :buildSrc:upstreamHistoryTest` needs the baseline commit in the clone and fails clearly without
  it. `UpstreamHistoryTest` compares the manifest with the Git tree, the mode counts, the five rows above
  (bytes, blob SHA-1, SHA-256) and the commit metadata with Git, and runs the history-aware change-notice check.
- GitHub Actions runs both on every pull request with full history
  (the `buildsrc-tests` job of `.github/workflows/compile-check.yml`).

## Reproduce the checks

Hosting facts (read-only; record the time with the results, a later state may legitimately differ):

```sh
date -u '+%Y-%m-%dT%H:%M:%SZ'
gh api repos/JetBrains/mcp-steroid --jq '{id,full_name,visibility,archived,disabled,fork,default_branch,created_at,license:.license.spdx_id}'
gh api repos/jonnyzzz/mcp-steroid --jq '{id,full_name,visibility,archived,disabled,fork,default_branch,created_at,parent:.parent.full_name,parent_id:.parent.id,source:.source.full_name,source_id:.source.id}'
gh api repos/JetBrains/mcp-steroid/commits/main --jq '{sha,tree:.commit.tree.sha,date:.commit.committer.date}'
gh api repos/jonnyzzz/mcp-steroid/commits/main --jq '{sha,tree:.commit.tree.sha}'
gh api repos/jonnyzzz/mcp-steroid/pulls/6 --jq '{state,base:.base.ref,base_sha:.base.sha,head:.head.ref,head_sha:.head.sha}'
for f in LICENSE NOTICE EULA README.md VERSION; do
  gh api "repos/JetBrains/mcp-steroid/contents/$f?ref=1c71281651238ddff5b19e11c00ebf0dafe05f93" --jq '"\(.path) \(.sha) \(.size)"'
done
```

Compare the pinned revision with GitHub and reproduce the Git evidence from a clone that contains both commits:

```sh
set -eu
base=1c71281651238ddff5b19e11c00ebf0dafe05f93
reviewed=bfe38007117cd2f6ae90199caffb61db46aabd5a
gh api "repos/JetBrains/mcp-steroid/commits/$base" --jq '{sha,tree:.commit.tree.sha,parents:[.parents[].sha]}'
git show -s --format='%H %T %P %aI %cI %s' "$base"
git ls-tree -r "$base" | awk '{print $1}' | sort | uniq -c
git merge-base --is-ancestor "$base" "$reviewed"
git rev-list --count "$base..$reviewed"
git diff --name-status -M -C --find-copies-harder "$base" "$reviewed" | cut -c1 | sort | uniq -c
python3 - "$base" "$reviewed" <<'PY'
import hashlib, subprocess, sys
base, reviewed = sys.argv[1:]
def git(*args):
    return subprocess.check_output(["git", *args])

rows = git("ls-tree", "-r", "-z", base).split(b"\0")
regular = {}
for row in filter(None, rows):
    metadata, path = row.split(b"\t", 1)
    mode, kind, oid = metadata.split()
    if mode in (b"100644", b"100755"):
        regular[path] = oid
manifest = git("show", reviewed + ":buildSrc/src/test/resources/upstream-snapshot-files.txt")
records = [line.split(b" ", 1) for line in manifest.splitlines() if line and not line.startswith(b"#")]
if len(records) != len(regular) or {p: oid for oid, p in records} != regular:
    sys.exit("Snapshot manifest differs from the upstream tree")
print(len(regular), "regular files verified")
print("manifest", len(manifest), hashlib.sha256(manifest).hexdigest())
for name in ("LICENSE", "NOTICE", "EULA", "README.md", "VERSION"):
    data = git("show", base + ":" + name)
    print(name, len(data), regular[name.encode()].decode(), hashlib.sha256(data).hexdigest())
PY
```

The Git and Python commands use the clone's local objects. The GitHub API calls verify the hosting
metadata and require network access.

## What this record does not establish

This record describes public hosting metadata and Git content. GitHub parentage does not establish
endorsement, ownership or control of a JetBrains Marketplace listing, authorization to use logos, or
permission to publish binaries. Repository metadata does not establish a transfer date, licensing clearance
or commercial rights. Preserve the observation above when adding later dated observations. Changing the
baseline requires a separately reviewed decision and regenerated evidence.

## Later observations

Append each new observation below as its own dated section, with the query time in UTC.

### Observation of 14 December 2026

The public GitHub REST API was checked at 06:28:07–06:28:10 UTC before this documentation change.
Both `main` tips remained at the pinned baseline. The repository IDs and the fork's parent and source
matched the 13 December observation.

[PR #6](https://github.com/jonnyzzz/mcp-steroid/pull/6) remained open on `notice-based-on-jetbrains`,
with base `main` at `1c71281651238ddff5b19e11c00ebf0dafe05f93` and observed head
[`a8514ab3480185c818e1da1639865fb7fd2df7a7`](https://github.com/jonnyzzz/mcp-steroid/commit/a8514ab3480185c818e1da1639865fb7fd2df7a7).
At that head `VERSION` was `0.128`. The branch was 21 commits ahead of the base and 0 behind. The GitHub
API reported 74 changed paths. The local Git comparison with rename and copy detection counted
54 modified, 12 added and 8 deleted paths.
