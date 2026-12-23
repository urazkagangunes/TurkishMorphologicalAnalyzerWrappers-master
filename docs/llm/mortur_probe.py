"""One optional live batch or an offline check of the 60 captured MorTur responses."""
import argparse
from collections import Counter
import csv
import json
from pathlib import Path
import shutil
import subprocess

from archive_tables import ROOT, SINGLE, read, require, write
from audit_mortur import benchmark, digest, locate, lower_tr, parse_blocks, projected_root, root

PLAN = Path(__file__).with_name("mortur-probe-inputs.tsv")

# Post-hoc inspection of the seven stem markers observed in the control mismatches.
# This mapping never feeds the Java wrapper or any benchmark decision.
MARKERS = {"{rP}": "p", "{rT}": "t", "{synIn}": "ı", "{synUn}": "u",
           "{synIv}": "ı", "{E}": "e", "{rEÜ}": ""}


def inputs():
    with PLAN.open(encoding="utf-8", newline="") as stream:
        plan = list(csv.DictReader(stream, delimiter="\t"))
    require(Counter(r["group"] for r in plan) == {"name": 20, "noun": 10, "verb": 10}, "Plan size")
    cases = {f"{s}:{i}": (c["A"], "NA") if s in SINGLE else (c["B"], c["A"])
             for s, i, c in read(ROOT / "cases3.xlsx")}
    result = []
    for row in plan:
        group, cid, word, ref = (row[k] for k in ("group", "id", "token", "reference"))
        if not cid.startswith("control-"):
            require(cases[cid] == (word, ref), cid)
        result.append((group, cid, word, ref))
        if group == "name":
            require(cid.startswith("IS_OA:") and ref == "NA", cid)
            result.append(("lowercase", cid, lower_tr(word), ref))
    require(len({x[2] for x in result}) == 60, "Duplicate spelling")
    return result


def capture(folder, launcher, tokens):
    # Keep the local installation and prior batches untouched.
    work = folder / "work"
    work.mkdir()
    shutil.copyfile(launcher, work / "MorTurLauncher.bat")
    (work / "tokens.txt").write_bytes("\n".join(tokens).encode("utf-8"))
    subprocess.run(["javac", "-encoding", "UTF-8", "-sourcepath", "src/main/java",
                    "-d", str(work), "src/test/java/MorTurProbe.java"], check=True)
    print("Launcher SHA-256", digest(work / "MorTurLauncher.bat"), flush=True)
    subprocess.run(["java", "-cp", str(work), "MorTurProbe", str(work)], check=True)
    source, = work.glob("mortur-in-*.txt")
    out = work / source.name.replace("-in-", "-out-")
    require(source.read_bytes() == (work / "tokens.txt").read_bytes(), "Input mismatch")
    require(out.with_suffix(".txt.log").stat().st_size == 0, "Nonempty HFST stderr")
    require(out.read_bytes().decode("utf-8").count("\r") == 0, "Unexpected CR in HFST response")
    print("Input SHA-256", digest(source), "output SHA-256", digest(out))
    # Preserve blank lines between response blocks and the Java adapter's complete output.
    payload = {"tokens": tokens, "root_policy": "projected-v1", "hfst": out.read_text(encoding="utf-8"),
               "java": [line.split("\t") for line in (work / "wrapper.tsv").read_text(encoding="utf-8").splitlines()]}
    with (folder / "responses.json").open("x", encoding="utf-8", newline="\n") as stream:
        json.dump(payload, stream, ensure_ascii=False, indent=2)
        stream.write("\n")
    return payload


def compare_archive(folder, plan, blocks, archive):
    groups, _ = benchmark()
    files = locate(archive, groups)
    sought = {item[2]: block for item, block in zip(plan, blocks)}
    rows = []
    for group, cases in groups.items():
        path = files[group]
        out = path.with_name(path.name.replace("mortur-in-", "mortur-out-"))
        old = parse_blocks(out.read_text(encoding="utf-8"), [item[1] for item in cases])
        for (cid, token, _, _), values in zip(cases, old):
            if token in sought:
                rows.append([cid, token, len(values), len(sought[token]), int(values == sought[token])])
    write(folder, "archive.tsv", "old_id token old_count new_count same_ordered_expressions", rows)


def report(plan, payload, folder, archive):
    tokens = [row[2] for row in plan]
    # Unversioned captures predate the correction and retain their original roots.
    extract = {"prefix": root, "projected-v1": projected_root}[payload.get("root_policy", "prefix")]
    require(tokens == payload["tokens"], "Wrong input sequence")
    blocks = list(parse_blocks(payload["hfst"], tokens))
    expected, data, markers = [], [], []
    for (group, cid, token, reference), analyses in zip(plan, blocks):
        roots = [extract(a) for a in analyses]
        if not analyses:
            expected.append([token, "0", "NA", "NA"])
        for i, (r, a) in enumerate(zip(roots, analyses), 1):
            expected.append([token, str(i), r, a])
        match = "NA" if reference == "NA" else int(reference in roots)
        if match == 0 and analyses and extract is root:
            for stem in dict.fromkeys(a.split("<", 1)[0] for a in analyses):
                if "{" not in stem:
                    continue
                preview = stem
                for symbol, replacement in MARKERS.items():
                    preview = preview.replace(symbol, replacement)
                markers.append([cid, token, reference, stem, root(stem), preview, int(preview == reference)])
        data.append([group, cid, token, reference, "CANDIDATES" if analyses else "+?",
                     len(analyses), "|".join(dict.fromkeys(roots)) or "NA", match,
                     analyses[0] if analyses else "NA"])
    require(payload["java"] == expected, "Raw HFST expressions or reconstructed roots differ from Java")
    write(folder, "cases.tsv", "group source_id token reference status candidates roots exact_any first_expression", data)
    write(folder, "markers.tsv", "source_id token reference marked_stem wrapper_root preview preview_matches", markers)
    if archive:
        compare_archive(folder, plan, blocks, archive)
    for group in ("name", "lowercase", "noun", "verb"):
        rows = [row for row in data if row[0] == group]
        print(group, len(rows), "covered", sum(row[5] > 0 for row in rows),
              "exact", sum(row[7] == 1 for row in rows) if rows[0][7] != "NA" else "NA")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--launcher", type=Path, help="Run a single batch with a standalone Windows launcher")
    mode.add_argument("--replay", type=Path, help="Check a saved responses.json without invoking MorTur")
    parser.add_argument("--archive", type=Path, help="Compare shared spellings against historical HFST files")
    args = parser.parse_args()
    plan = inputs()
    args.output.mkdir(parents=True, exist_ok=False)
    if args.launcher:
        saved = capture(args.output, args.launcher, [r[2] for r in plan])
    else:
        saved = json.loads(args.replay.read_text(encoding="utf-8"))
    report(plan, saved, args.output, args.archive)
