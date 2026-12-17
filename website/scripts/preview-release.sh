#!/bin/sh
# Copyright 2026 Eugene Petrenko. Licensed under the Apache License, Version 2.0.
set -eu

if [ "$#" -ne 2 ]; then
    echo "Usage: $0 /absolute/path/to/plugin.zip /absolute/path/to/devrig.zip" >&2
    exit 2
fi
root=$(CDPATH='' cd "$(dirname "$0")/../.." && pwd)
plugin_zip="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
devrig_zip="$(cd "$(dirname "$2")" && pwd)/$(basename "$2")"
preview=$(mktemp -d "${TMPDIR:-/tmp}/devrig-site-preview.XXXXXX")
cp -R "$root/website/content" "$root/website/layouts" "$root/website/static" "$preview/"
version=$(cat "$root/VERSION")
sed "s/^  version = .*/  version = \"$version\"/" "$root/website/hugo.toml" > "$preview/hugo.toml"

cd "$root"
./gradlew --console=plain :website-gen:generateWebsitePreview \
    "-PpreviewSource=$preview" "-PpreviewPluginZip=$plugin_zip" "-PpreviewDevrigZip=$devrig_zip"
docker run --rm --user "$(id -u):$(id -g)" -v "$preview:/src" -w /src \
    hugomods/hugo:exts-0.142.0 --destination /src/public
sh website/scripts/assert-canonicalization.sh "$preview/public"
python3 website/scripts/check-release-preview.py "$preview/public" "$root" "$plugin_zip" "$devrig_zip"
printf 'Preview directory: %s\n' "$preview/public"
