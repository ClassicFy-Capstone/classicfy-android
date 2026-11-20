"""Project ATEPP 1.2 album titles and track durations for playable service entries.

ATEPP is CC BY 4.0: https://github.com/tangjjbetsy/ATEPP
The source metadata CSV is passed explicitly and is never modified.
"""

import argparse
import csv
from decimal import Decimal, InvalidOperation
from pathlib import Path
import re


ROOT = Path(__file__).resolve().parents[1]
CATALOG = ROOT / "app/src/main/assets/atepp_catalog.csv"
OUTPUT = ROOT / "app/src/main/assets/atepp_performance_display_metadata.csv"
VIDEO_ID = re.compile(r"[A-Za-z0-9_-]{11}")


def playable(row):
    try:
        start = Decimal(row["youtube_start_seconds"])
        end = Decimal(row["youtube_end_seconds"])
    except InvalidOperation:
        return False
    return (
        row["youtube_match_status"] == "matched_auto"
        and VIDEO_ID.fullmatch(row["youtube_video_id"]) is not None
        and start.is_finite() and end.is_finite()
        and start >= 0 and end > start
    )


def generate(metadata_path):
    with CATALOG.open(encoding="utf-8-sig", newline="") as source:
        service = [row for row in csv.DictReader(source) if playable(row)]
    with metadata_path.open(encoding="utf-8-sig", errors="replace", newline="") as source:
        rows = list(csv.DictReader(source))

    counts = {}
    metadata = {}
    for row in rows:
        perf_id = row["perf_id"]
        counts[perf_id] = counts.get(perf_id, 0) + 1
        metadata[perf_id] = row

    projected = []
    for row in service:
        perf_id = row["perf_id"]
        if counts.get(perf_id) != 1:
            raise ValueError(f"Expected one ATEPP metadata row for {perf_id}")
        original = metadata[perf_id]
        album = original["album"]
        duration_text = original["track_duration"]
        try:
            duration = Decimal(duration_text)
        except InvalidOperation as error:
            raise ValueError(f"Invalid track duration for {perf_id}") from error
        if not album.strip() or not duration.is_finite() or duration <= 0:
            raise ValueError(f"Missing or invalid display metadata for {perf_id}")
        projected.append((perf_id, album, duration_text))

    if len({row[0] for row in projected}) != len(projected):
        raise ValueError("Duplicate service Performance ID")
    with OUTPUT.open("w", encoding="utf-8", newline="") as target:
        writer = csv.writer(target, lineterminator="\n")
        writer.writerow(("perf_id", "album_title", "track_duration_seconds"))
        writer.writerows(projected)
    print(f"Wrote {len(projected)} display records to {OUTPUT}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("metadata", type=Path, help="ATEPP-metadata-1.2.csv path")
    generate(parser.parse_args().metadata)
