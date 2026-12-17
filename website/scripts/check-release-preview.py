"""Check rendered copy and local release preview artifacts."""
from html.parser import HTMLParser
from pathlib import Path
import hashlib
import json
import re
import struct
import sys
import unittest
from urllib.parse import urlparse
import xml.etree.ElementTree as ET


UPSTREAM = "https://github.com/JetBrains/mcp-steroid"
NON_AFFILIATION = "This fork is not affiliated with, sponsored by, or endorsed by JetBrains."
MIXED_LABEL = "IntelliJ-based IDEs"
ACTIVE_PRODUCT_PATTERN = re.compile(
    r"JetBrains[- ]supported|IntelliJ-family IDEs?\b|IntelliJ IDEs?\b|JetBrains s\.r\.o\.",
    re.IGNORECASE,
)


class HtmlPage(HTMLParser):
    def __init__(self, source):
        super().__init__(convert_charrefs=True)
        self.chunks = []
        self.hrefs = set()
        self.images = set()
        self.meta = {}
        self.skip = False
        self.feed(source)

    @property
    def text(self):
        return " ".join(" ".join(self.chunks).split())

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag in {"script", "style"}:
            self.skip = True
        if tag in {"a", "link"} and "href" in attrs:
            self.hrefs.add(attrs["href"])
        if tag == "img" and "src" in attrs:
            self.images.add(attrs["src"])
        if tag == "meta" and "content" in attrs:
            self.meta[attrs.get("property", attrs.get("name"))] = attrs["content"]

    def handle_endtag(self, tag):
        if tag in {"script", "style"}:
            self.skip = False

    def handle_data(self, data):
        if not self.skip:
            self.chunks.append(data)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def check_copy(text, mixed=False):
    require(not ACTIVE_PRODUCT_PATTERN.search(text), "Obsolete product or affiliation wording")
    if mixed:
        require("Android Studio" in text, "Mixed IDE list is missing Android Studio")
        require(MIXED_LABEL.lower() in text.lower() or "An IntelliJ-based IDE" in text,
                "Mixed IDE list is missing its IntelliJ-based label")
        for sentence in re.split(r"(?<=[.!?])\s+", text):
            require(not re.search(r"JetBrains IDEs?\s*(?:—|–|:|such as|includ(?:e|ing))[^.!?]*Android Studio", sentence),
                    "Android Studio is listed as a JetBrains IDE")


def check_attribution(page):
    require(NON_AFFILIATION in page.text, "Missing fork disclaimer")
    require("Eugene Petrenko maintains this fork of JetBrains/mcp-steroid" in page.text,
            "Missing fork maintainer attribution")
    require(UPSTREAM in page.hrefs, "Missing upstream link")


def check_preview(site, repo, plugin, devrig):
    def page(relative):
        return HtmlPage((site / relative / "index.html").read_text(encoding="utf-8"))

    for name in ("LICENSE", "NOTICE", "EULA"):
        require((site / name).read_bytes() == (repo / name).read_bytes(), f"Stale {name}")

    for route in ("", "demos", "docs/capabilities", "docs/getting-started", "docs/devrig",
                  "docs/need-your-experiments-and-support"):
        rendered = page(route)
        check_copy(rendered.text, mixed=route in {"docs/capabilities", "docs/getting-started"})
        check_attribution(rendered)
        for name in ("LICENSE", "NOTICE", "EULA"):
            require(f"/{name}" in rendered.hrefs, f"{route} missing {name} link")
    require("JetBrains-supported" in page("releases/0.92.0").text
            or "JetBrains-supported" in page("releases/0.92.0").meta.get("description", ""),
            "Archived 0.92.0 wording changed")

    version = (repo / "VERSION").read_text(encoding="utf-8").strip()
    require(json.loads((site / "version.json").read_bytes()) == {"version-base": version}, "Wrong version.json")
    release = f"https://github.com/jonnyzzz/mcp-steroid/releases/download/v{version}"
    published_paths = page(f"releases/{version}").hrefs
    for name in (plugin.name, devrig.name, "LICENSE", "NOTICE", "EULA"):
        require(f"{release}/{name}" in published_paths, f"Missing fixture release link: {name}")

    idea_plugin = ET.parse(site / "updatePlugins.xml").find(".//plugin")
    require(idea_plugin is not None, "Missing plugin feed entry")
    require(idea_plugin.get("id") == "com.jonnyzzz.mcp-steroid", "Unexpected plugin ID")
    require(idea_plugin.get("url") == f"{release}/{plugin.name}", "Wrong feed download URL")
    require(version in idea_plugin.get("version", ""), "Wrong feed version")
    check_attribution(HtmlPage(idea_plugin.findtext("description")))
    with devrig.open("rb") as archive:
        digest = hashlib.file_digest(archive, "sha256").hexdigest()
    for name in ("install.sh", "install.ps1"):
        script = (site / name).read_text(encoding="ascii")
        require(f"{release}/{devrig.name}" in script and digest in script, f"Wrong devrig asset in {name}")
        require("https://example.invalid/jdk-" in script, f"{name} must use fixture JDK metadata")
    home = page("")
    require("https://plugins.jetbrains.com/plugin/30019-mcp-steroid" in home.hrefs, "Missing Marketplace link")
    require("/pluginIcon.svg" in home.images and "/devrig-bridge.svg" in home.images, "Missing branding assets")
    for image_name in ("pluginIcon.svg", "devrig-bridge.svg"):
        require(ET.parse(site / image_name).getroot().tag.endswith("}svg"), f"Invalid {image_name}")
    image = urlparse(home.meta["og:image"])
    require(image.path == urlparse(home.meta["twitter:image"]).path == "/og-devrig.png", "Wrong share image URL")
    with (site / image.path.lstrip("/")).open("rb") as png:
        header = png.read(24)
    require(header[:8] == b"\x89PNG\r\n\x1a\n", "Invalid share image")
    width, height = struct.unpack(">II", header[16:24])
    require(str(width) == home.meta["og:image:width"] and str(height) == home.meta["og:image:height"],
            "Social metadata must match its PNG dimensions")
    print("Release preview passed: attribution, product names, legal bytes, feed, version, installers, links and assets")


class BrandCopyTest(unittest.TestCase):
    def test_correct_label_and_attribution(self):
        check_copy("IntelliJ-based IDEs include IntelliJ IDEA and Android Studio.", mixed=True)
        check_attribution(HtmlPage(f'<p>Eugene Petrenko maintains this fork of <a href="{UPSTREAM}">'
                                   f'JetBrains/mcp-steroid</a>. {NON_AFFILIATION}</p>'))

    def test_rejects_mixed_classification_and_active_support_claim(self):
        for text, mixed in (
            ("JetBrains IDEs include IntelliJ IDEA and Android Studio.", True),
            ("IntelliJ-based IDEs. JetBrains IDEs: IntelliJ IDEA and Android Studio.", True),
            ("JetBrains-supported", False),
            ("Works in IntelliJ-family IDEs.", False),
        ):
            with self.subTest(text=text), self.assertRaises(ValueError):
                check_copy(text, mixed)

    def test_rejects_missing_upstream_link(self):
        with self.assertRaisesRegex(ValueError, "Missing upstream link"):
            check_attribution(HtmlPage(f"Eugene Petrenko maintains this fork of JetBrains/mcp-steroid. {NON_AFFILIATION}"))


if __name__ == "__main__":
    if sys.argv[1:] == ["--self-test"]:
        unittest.main(argv=[sys.argv[0]])
    else:
        check_preview(*map(Path, sys.argv[1:]))
