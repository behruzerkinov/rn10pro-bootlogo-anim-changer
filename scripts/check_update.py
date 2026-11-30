#!/usr/bin/env python3
"""
check_update.py - Dedicated GitHub release and update checker for Sweet Logo Studio.
Queries GitHub Releases API, compares with local build.gradle.kts version, and displays release catalog.
"""

import argparse
import json
import os
import re
import sys
import urllib.request
import urllib.error

DEFAULT_REPO = "behruzerkinov/rn10pro-bootlogo-anim-changer"
SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
PROJECT_ROOT = os.path.abspath(os.path.join(SCRIPT_DIR, ".."))
GRADLE_PATH = os.path.join(PROJECT_ROOT, "android", "app", "build.gradle.kts")


def get_local_version():
    """Extract versionName and versionCode from build.gradle.kts."""
    if not os.path.exists(GRADLE_PATH):
        return None, None
    version_name = None
    version_code = None
    with open(GRADLE_PATH, "r", encoding="utf-8") as f:
        content = f.read()
        name_match = re.search(r'versionName\s*=\s*"([^"]+)"', content)
        if name_match:
            version_name = name_match.group(1)
        code_match = re.search(r'versionCode\s*=\s*(\d+)', content)
        if code_match:
            version_code = int(code_match.group(1))
    return version_name, version_code


def parse_semver(ver_str):
    """Parse v1.2.3 or 1.2.3 into a tuple of ints."""
    if not ver_str:
        return (0, 0, 0)
    cleaned = ver_str.lstrip("vV").strip()
    parts = []
    for p in cleaned.split("."):
        m = re.match(r"^(\d+)", p)
        if m:
            parts.append(int(m.group(1)))
        else:
            parts.append(0)
    while len(parts) < 3:
        parts.append(0)
    return tuple(parts[:3])


def is_newer(remote_tag, local_ver):
    """Return True if remote_tag is strictly newer than local_ver."""
    return parse_semver(remote_tag) > parse_semver(local_ver)


def fetch_releases(repo, latest_only=True):
    """Fetch release catalog from GitHub API."""
    url = f"https://api.github.com/repos/{repo}/releases"
    if latest_only:
        url += "/latest"
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": "SweetLogoStudio-UpdateChecker",
            "Accept": "application/vnd.github.v3+json",
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            data = resp.read().decode("utf-8")
            return json.loads(data)
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return None
        raise
    except Exception as e:
        print(f"Error checking releases: {e}", file=sys.stderr)
        return None


def format_size(bytes_num):
    """Format bytes into MB or KB."""
    if bytes_num is None:
        return "Unknown size"
    mb = bytes_num / (1024 * 1024)
    if mb >= 1.0:
        return f"{mb:.2f} MB"
    kb = bytes_num / 1024
    return f"{kb:.1f} KB"


def download_apk(url, dest_path):
    """Download APK file with native progress bar."""
    print(f"Downloading: {url}")
    print(f"Destination: {dest_path}")
    os.makedirs(os.path.dirname(os.path.abspath(dest_path)), exist_ok=True)
    req = urllib.request.Request(url, headers={"User-Agent": "SweetLogoStudio-Downloader"})

    # Check for resume support
    existing_size = 0
    if os.path.exists(dest_path):
        existing_size = os.path.getsize(dest_path)
        req.add_header("Range", f"bytes={existing_size}-")

    with urllib.request.urlopen(req, timeout=30) as response:
        total_size = response.getheader("Content-Length")
        if total_size:
            total_size = int(total_size) + existing_size
        else:
            total_size = None

        mode = "ab" if existing_size > 0 else "wb"
        downloaded = existing_size

        with open(dest_path, mode) as out_file:
            while True:
                chunk = response.read(64 * 1024)
                if not chunk:
                    break
                out_file.write(chunk)
                downloaded += len(chunk)
                if total_size:
                    percent = (downloaded / total_size) * 100
                    bar_len = 30
                    filled = int(bar_len * downloaded / total_size)
                    bar = "=" * filled + "-" * (bar_len - filled)
                    sys.stdout.write(f"\r[{bar}] {percent:5.1f}% ({format_size(downloaded)} / {format_size(total_size)})")
                    sys.stdout.flush()
                else:
                    sys.stdout.write(f"\rDownloaded {format_size(downloaded)}")
                    sys.stdout.flush()

    print("\nDownload complete!")


def main():
    parser = argparse.ArgumentParser(description="Check GitHub releases for Sweet Logo Studio.")
    parser.add_argument("--repo", default=DEFAULT_REPO, help=f"GitHub repository (default: {DEFAULT_REPO})")
    parser.add_argument("--catalog", action="store_true", help="List full release catalog instead of only latest")
    parser.add_argument("--json", action="store_true", help="Output raw JSON")
    parser.add_argument("--download", metavar="DIR", help="Download latest APK to target directory")
    args = parser.parse_args()

    local_name, local_code = get_local_version()

    if args.catalog:
        releases = fetch_releases(args.repo, latest_only=False)
        if not releases:
            print("No releases found or failed to fetch.")
            sys.exit(1)
        if args.json:
            print(json.dumps(releases, indent=2))
            return
        print(f"=== Release Catalog for {args.repo} ===")
        print(f"Local version: {local_name} (code: {local_code})\n")
        for rel in releases:
            tag = rel.get("tag_name", "untagged")
            name = rel.get("name", "")
            date = rel.get("published_at", "")[:10]
            newer = is_newer(tag, local_name) if local_name else False
            flag = "[NEWER]" if newer else ""
            print(f"- {tag} ({name}) - {date} {flag}")
            for asset in rel.get("assets", []):
                aname = asset.get("name", "")
                asize = format_size(asset.get("size"))
                aurl = asset.get("browser_download_url", "")
                print(f"    * Asset: {aname} ({asize})")
                print(f"      URL: {aurl}")
        return

    latest = fetch_releases(args.repo, latest_only=True)
    if not latest:
        print(f"No releases found for {args.repo}")
        sys.exit(1)

    if args.json:
        result = {
            "local_version": local_name,
            "local_code": local_code,
            "latest_release": latest,
            "update_available": is_newer(latest.get("tag_name", ""), local_name) if local_name else False,
        }
        print(json.dumps(result, indent=2))
        return

    tag = latest.get("tag_name", "")
    name = latest.get("name", tag)
    body = latest.get("body", "").strip()
    date = latest.get("published_at", "")[:10]
    assets = latest.get("assets", [])

    apk_asset = None
    for a in assets:
        if a.get("name", "").endswith(".apk"):
            apk_asset = a
            break

    print(f"=== Sweet Logo Studio Update Checker ===")
    print(f"Repository:    {args.repo}")
    print(f"Local version: {local_name} (code: {local_code})")
    print(f"Latest tag:    {tag} ({name})")
    print(f"Published:     {date}")

    if local_name and is_newer(tag, local_name):
        print(f"\n>>> UPDATE AVAILABLE: {local_name} -> {tag} <<<")
    else:
        print(f"\n>>> App is up to date ({local_name}). <<<")

    if apk_asset:
        print(f"\nAPK:  {apk_asset.get('name')}")
        print(f"Size: {format_size(apk_asset.get('size'))}")
        print(f"URL:  {apk_asset.get('browser_download_url')}")
    else:
        print("\nNo APK asset attached to this release.")

    if body:
        print("\n--- Release Notes ---")
        print(body[:500] + ("..." if len(body) > 500 else ""))

    if args.download and apk_asset:
        dest = os.path.join(args.download, apk_asset.get("name"))
        download_apk(apk_asset.get("browser_download_url"), dest)


if __name__ == "__main__":
    main()
