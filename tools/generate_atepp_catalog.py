"""Project the ATEPP YouTube CSV into the Android service catalog.

Usage: python tools/generate_atepp_catalog.py PATH_TO_atepp_style_selected_youtube.zip
"""

import csv
import io
import re
import sys
import zipfile
from pathlib import Path
from urllib.parse import parse_qs, urlparse


SOURCE = "atepp_style_selected_youtube/youtube_matches.csv"
DESTINATION = Path(__file__).resolve().parents[1] / "app/src/main/assets/atepp_catalog.csv"
FIELDS = (
    "perf_id", "composition_id", "composer", "track", "artist", "youtube_url",
    "youtube_video_id", "youtube_match_status", "youtube_human_verified",
    "youtube_exact_accuracy_measured", "youtube_start_seconds", "youtube_end_seconds",
    "tempo_mean", "rubato_median_abs", "dynamics_mean", "articulation_mean",
    "pedal_depth_mean",
)
VIDEO_ID = re.compile(r"[A-Za-z0-9_-]{11}\Z")


def video_id(url):
    parsed = urlparse(url)
    host = (parsed.hostname or "").lower()
    if host in ("youtube.com", "www.youtube.com", "m.youtube.com") and parsed.path == "/watch":
        candidate = parse_qs(parsed.query).get("v", [""])[0]
    elif host == "youtu.be":
        candidate = parsed.path.lstrip("/")
    elif host in ("youtube.com", "www.youtube.com") and parsed.path.startswith("/embed/"):
        candidate = parsed.path.removeprefix("/embed/")
    else:
        return ""
    return candidate if VIDEO_ID.fullmatch(candidate) else ""


def generate(archive_path, destination=DESTINATION):
    seen = set()
    with zipfile.ZipFile(archive_path) as archive:
        with io.TextIOWrapper(archive.open(SOURCE), encoding="utf-8-sig", newline="") as source:
            rows = list(csv.DictReader(source))
    projected = []
    for row in rows:
        perf_id, composition_id = row["perf_id"], row["composition_id"]
        if not perf_id.isdecimal() or not composition_id.isdecimal():
            raise ValueError(f"Invalid source ID: {perf_id!r}, {composition_id!r}")
        if perf_id in seen:
            raise ValueError(f"Duplicate perf_id: {perf_id}")
        seen.add(perf_id)
        item = {field: row[field] for field in FIELDS if field != "youtube_video_id"}
        item["youtube_video_id"] = video_id(row["youtube_url"])
        projected.append(item)
    destination.parent.mkdir(parents=True, exist_ok=True)
    with destination.open("w", encoding="utf-8", newline="") as output:
        writer = csv.DictWriter(output, fieldnames=FIELDS, lineterminator="\n")
        writer.writeheader()
        writer.writerows(projected)
    print(f"Wrote {len(projected)} performances to {destination} ({destination.stat().st_size} bytes)")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: python tools/generate_atepp_catalog.py PATH_TO_ZIP")
    generate(Path(sys.argv[1]))
