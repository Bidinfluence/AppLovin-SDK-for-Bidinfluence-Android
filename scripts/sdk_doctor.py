#!/usr/bin/env python3
"""Bidinfluence AppLovin adapter doctor — source and staged AAR checks."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

REQUIRED_FILES = [
    "settings.gradle.kts",
    "build.gradle.kts",
    "applovin-adapter/build.gradle.kts",
    "applovin-adapter/src/main/java/com/applovin/mediation/adapters/BidinfluenceMediationAdapter.java",
    "sdk/build.gradle.kts",
    "sdk/src/main/java/com/bidinfluence/sdk/BidinfluenceSDK.java",
    "README.md",
    "RELEASE.md",
    "CHANGELOG.md",
    "scripts/sdk_doctor.py",
]

FORBIDDEN_SOURCE_MARKERS = [
    "com.bidscube.sdk",
    "BidscubeMediationAdapter",
    "com.bidscube:applovin-bidscube",
]

REQUIRED_ADAPTER_MARKERS = [
    "BidinfluenceSDK",
    "MaxAdViewAdapter",
    "MaxInterstitialAdapter",
    "MaxRewardedAdapter",
    "MaxSignalProvider",
    "showInterstitialVideoAd",
    "showRewardedVideoAd",
    "getImageAdView",
]

STAGED_AARS = [
    "applovin-bidinfluence-max-adapter-lite-no-video-1.0.0.aar",
    "applovin-bidinfluence-max-adapter-full-video-1.0.0.aar",
]


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", default=".")
    parser.add_argument("--staged-aars")
    parser.add_argument("--json")
    parser.add_argument("--markdown")
    parser.add_argument("--strict", action="store_true")
    args = parser.parse_args()

    repo = Path(args.repo).resolve()
    checks = []

    def add(name: str, ok: bool, detail: str) -> None:
        checks.append({"name": name, "status": "PASS" if ok else "FAIL", "detail": detail})

    for rel in REQUIRED_FILES:
        add(f"file:{rel}", (repo / rel).is_file(), rel)

    adapter = repo / "applovin-adapter/src/main/java/com/applovin/mediation/adapters/BidinfluenceMediationAdapter.java"
    adapter_text = adapter.read_text(encoding="utf-8") if adapter.is_file() else ""
    for marker in REQUIRED_ADAPTER_MARKERS:
        add(f"adapter:{marker}", marker in adapter_text, marker)

    gradle_text = (repo / "applovin-adapter/build.gradle.kts").read_text(encoding="utf-8")
    add("version:adapter-default", '"1.0.0"' in gradle_text, "adapter default version 1.0.0")
    add("maven:group", 'groupId = "com.bidinfluence"' in gradle_text, "group com.bidinfluence")
    add("flavor:lite", "liteNoVideo" in gradle_text, "liteNoVideo flavor")
    add("flavor:full", "fullVideo" in gradle_text, "fullVideo flavor")
    add("no-embedded-sdk-module-required", "sdk/src/main/java/com/bidscube" not in gradle_text, "adapter does not vendor Bidscube SDK")

    source_roots = [
        repo / "applovin-adapter/src",
        repo / "README.md",
        repo / "applovin-adapter/README.md",
    ]
    leftover = []
    for root in source_roots:
        paths = [root] if root.is_file() else list(root.rglob("*"))
        for path in paths:
            if not path.is_file() or path.suffix not in {".java", ".md", ".kts", ".xml", ".pro"}:
                continue
            text = path.read_text(encoding="utf-8", errors="ignore")
            for marker in FORBIDDEN_SOURCE_MARKERS:
                if marker in text:
                    leftover.append(f"{path.relative_to(repo)}:{marker}")
    add("no-bidscube-leftovers", not leftover, ", ".join(leftover) if leftover else "clean")

    if args.staged_aars:
        staged = Path(args.staged_aars)
        if not staged.is_absolute():
            staged = repo / staged
        for name in STAGED_AARS:
            add(f"aar:{name}", (staged / name).is_file(), str(staged / name))

    failed = [c for c in checks if c["status"] == "FAIL"]
    report = {
        "failed": len(failed),
        "checks": checks,
    }

    if args.json:
        json_path = Path(args.json)
        if not json_path.is_absolute():
            json_path = repo / json_path
        json_path.parent.mkdir(parents=True, exist_ok=True)
        json_path.write_text(json.dumps(report, indent=2), encoding="utf-8")

    if args.markdown:
        md_path = Path(args.markdown)
        if not md_path.is_absolute():
            md_path = repo / md_path
        md_path.parent.mkdir(parents=True, exist_ok=True)
        lines = ["# Bidinfluence adapter doctor", ""]
        for check in checks:
            lines.append(f"- **{check['status']}** `{check['name']}` — {check['detail']}")
        md_path.write_text("\n".join(lines) + "\n", encoding="utf-8")

    for check in checks:
        print(f"{check['status']}: {check['name']} — {check['detail']}")

    if failed and args.strict:
        return 1
    return 0 if not failed else 1


if __name__ == "__main__":
    sys.exit(main())
