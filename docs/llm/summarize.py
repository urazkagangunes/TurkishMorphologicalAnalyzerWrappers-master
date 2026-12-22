"""Recount saved output statuses, without running Ollama or assigning linguistic scores."""
import argparse
from collections import Counter, defaultdict
import csv
import json
from pathlib import Path
import sys

STATUSES = ("ANALYSIS", "ABSTAINED", "INVALID_EXPRESSION", "INVALID_JSON",
            "INVALID_SCHEMA", "TRUNCATED", "API_ERROR", "TRANSPORT_ERROR")


def summarize(folder, prompts):
    meta = json.loads((folder / "manifest.json").read_text(encoding="utf-8"))
    request = meta["requestTemplate"]
    condition = meta["condition"]
    if request["system"] != prompts["system"] or request["prompt"] != prompts[condition]:
        raise ValueError(f"{folder} uses a different prompt version")
    counts = defaultdict(Counter)
    seen = set()
    with (folder / "predictions.jsonl").open(encoding="utf-8") as stream:
        for line in stream:
            row = json.loads(line)
            key = row["id"]
            status = row["prediction"]["status"]
            if key in seen or status not in STATUSES:
                raise ValueError(f"Duplicate ID or unknown status in {folder} at {key}")
            seen.add(key)
            category = key.split(":")[0]
            counts[category][status] += 1
            if meta["mode"] == "benchmark":
                counts["ALL"][status] += 1
                if category != "IS_OA":
                    counts["WITHOUT_IS_OA"][status] += 1
    if len(seen) != meta["expected"]:
        raise ValueError(f"Incomplete run in {folder}, got {len(seen)} of {meta['expected']} rows")
    if meta["mode"] == "benchmark" and (len(seen) != 28900 or counts["ALL"]["API_ERROR"]
                                        or counts["ALL"]["TRANSPORT_ERROR"]):
        raise ValueError(f"Interrupted benchmark in {folder}")
    for group, c in counts.items():
        schema = c["ANALYSIS"] + c["ABSTAINED"] + c["INVALID_EXPRESSION"]
        valid_json = schema + c["INVALID_SCHEMA"]
        n = sum(c.values())
        yield [request["model"], condition, group, n, schema, *(c[s] for s in STATUSES),
               valid_json, round(100 * valid_json / n, 4), round(100 * schema / n, 4)]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("runs", nargs="+", type=Path)
    args = parser.parse_args()
    prompts = json.loads(Path(__file__).with_name("prompts.json").read_text(encoding="utf-8"))
    rows = [row for run in args.runs for row in summarize(run, prompts)]
    writer = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
    writer.writerow(["model", "condition", "group", "n", "schema_ok", *STATUSES,
                     "complete_json", "complete_json_pct", "schema_ok_pct"])
    writer.writerows(rows)


if __name__ == "__main__":
    main()
