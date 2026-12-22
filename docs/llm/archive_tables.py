"""Reconstruct archived paper tables with no analyzer or model calls. Run from repo root."""
import argparse
import csv
import re
from collections import Counter, defaultdict
from pathlib import Path
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path("Resources/Tests")
SINGLE = {"IS_OA", "IS_BILES", "IS_CA"}


def read(path):
    """Stream the sparse cells. Stored worksheet dimensions can omit populated rows."""
    with zipfile.ZipFile(path) as archive:
        shared = ET.fromstring(archive.read("xl/sharedStrings.xml"))
        strings = ["".join(t.text or "" for t in item.findall(".//{*}t")) for item in shared]
        book = ET.fromstring(archive.read("xl/workbook.xml"))
        rels = ET.fromstring(archive.read("xl/_rels/workbook.xml.rels"))
        targets = {item.get("Id"): item.get("Target") for item in rels}
        for sheet in book.findall(".//{*}sheet"):
            name = sheet.get("name")
            if name == "Summary":
                continue
            key = next(value for attr, value in sheet.items() if attr.endswith("}id"))
            target = targets[key]
            target = target.lstrip("/") if target.startswith("/") else "xl/" + target
            with archive.open(target) as stream:
                for _, row in ET.iterparse(stream):
                    if not row.tag.endswith("}row"):
                        continue
                    cells = {}
                    for cell in row.findall("{*}c"):
                        column = re.sub(r"\d", "", cell.get("r"))
                        value = cell.findtext("{*}v") or ""
                        if cell.get("t") == "s":
                            value = strings[int(value)]
                        elif cell.get("t") == "inlineStr":
                            value = "".join(cell.itertext())
                        if value.strip():
                            cells[column] = value.strip()
                    if cells:
                        yield name, int(row.get("r")), cells
                    row.clear()


def require(ok, message):
    if not ok:
        raise ValueError(message)


def write(folder, name, header, rows):
    with (folder / name).open("x", encoding="utf-8", newline="") as out:
        writer = csv.writer(out, delimiter="\t", lineterminator="\n")
        writer.writerow(header.split())
        writer.writerows(rows)


def load(files, columns, expected):
    result = {label: {} for label in columns}
    for path in files:
        for sheet, i, c in read(path):
            if i == 1:
                for label, col in columns.items():
                    require(c[col] == label, (path, sheet, label))
                continue
            key = (sheet, c["A"])
            for label, col in columns.items():
                require(c[col] in ("0", "1"), (path, key))
                pair = (int(c[col]), c.get(chr(ord(col)+1), ""))
                require(result[label].setdefault(key, pair) == pair, f"Conflict at {key}")
    for label, records in result.items():
        require(records.keys() == expected, f"Different cases for {label}")
    return result


def rates(label, records, mode):
    counts = defaultdict(Counter)
    for (category, _), (flag, expr) in records.items():
        counts[category]["n"] += 1
        counts[category]["hits"] += flag if mode == "stored_pass" else bool(expr)
    for scope in [*counts, "ALL", "WITHOUT_IS_OA"]:
        if scope == "ALL":
            groups = list(counts.values())
        elif scope == "WITHOUT_IS_OA":
            groups = [c for s, c in counts.items() if s != "IS_OA"]
        else:
            groups = [counts[scope]]
        n = sum(c["n"] for c in groups)
        hits = sum(c["hits"] for c in groups)
        macro = sum(c["hits"]/c["n"] for c in groups)/len(groups)
        yield [label, scope, mode, hits, n, f"{100*hits/n:.4f}", len(groups), f"{100*macro:.4f}"]


def word_lists(folder):
    rows = []
    for name, kind in (("F_VERB", "fiil"), ("IS_NOUN_ADJ", "isim")):
        with (Path("Datas") / name).open(encoding="utf-8-sig") as stream:
            words = Counter(s.strip() for s in stream if s.strip())
        for system, base, ext in (("dilbaz", "Outputs/", ".tsv"), ("zemberek", "Outputs/", ".tsv"),
                                  ("TRMorph", "", ".txt"), ("sak", "", ".txt"),
                                  ("google", "Outputs/", ".tsv"), ("mortur", "Outputs/", "3.tsv")):
            file = Path("Results") / f"{base}{system}-{kind}{ext}"
            failures = Counter()
            with file.open(encoding="utf-8-sig") as stream:
                for line in stream:
                    if line.strip() and line.strip() != "Wrapper\tWord":
                        failures[line.strip().split("\t")[-1]] += 1
            require(not (failures.keys() - words.keys()), file)
            rows.append([name, system, sum(words.values()), len(words), sum(failures.values()),
                         len(failures), f"{100*len(failures)/len(words):.4f}", file.as_posix()])
    write(folder, "table8-log-audit.tsv",
          "list system nonblank_rows distinct_inputs logged_rows distinct_logged distinct_logged_pct source", rows)


def main(out):
    cases = {}
    for sheet, i, c in read(ROOT / "cases3.xlsx"):
        title = c["A"] + (" | " + c["B"] if c.get("B") else "")
        cases[sheet, title] = (i, c)
    require(len(cases) == 28900, "Unexpected workbook")
    full = load([ROOT / "full-2026.xlsx"], {"Dilbaz": "B", "Zemberek": "D", "TRMorph": "F",
                "SakOffline": "H", "GoogleAnalyzer": "J", "MorTur": "L"}, cases.keys())
    subset = {k for k in cases if k[0] not in {"IS_OA", "IS_SD"}}
    itu = load([ROOT / "dilbaz-zemberek-itu-(IS_OA - IS_SD removed)-2026.xlsx"], {"ITUWeb": "F"}, subset)
    require(len(subset) == 3870, "Wrong ITU cohort")
    itu.update({name: {k: v for k, v in data.items() if k in subset} for name, data in full.items()})
    selected = {k for k, (i, _) in cases.items() if i != 1}
    llms = {}
    for shot, files in [("ZERO", sorted(ROOT.glob("llama-parse-only-batch-2026*.xlsx"))),
                        ("ONE", [ROOT / "llama-parse-one-shot-2026-1.xlsx"]),
                        ("FEW", [ROOT / "llama-parse-few-shot-2026-1.xlsx"])]:
        records = load(files, {"LlamaTurkish": "B"}, selected)["LlamaTurkish"]
        require(all(flag == bool(expr) for flag, expr in records.values()), shot)
        llms["Llama-" + shot] = records
    require(len(selected) == 28886, "Wrong archived cohort")
    out.mkdir(parents=True, exist_ok=False)
    header = "system scope metric hits n micro_pct categories macro_pct"
    for systems, name, mode in [(full, "table5", "stored_pass"), (itu, "itu-matched", "stored_pass"),
                                (llms, "table7", "expression_present")]:
        write(out, name + ".tsv", header,
              [row for system, records in systems.items() for row in rates(system, records, mode)])
    examples, omitted = [], []
    for key, (i, c) in cases.items():
        s = key[0]
        token = c["A"] if s in SINGLE else c["B"]
        case_id = f"{s}:{i}"
        if i == 1:
            omitted.append([case_id, token, "ZERO,ONE,FEW", "missing_first_row"])
        if i != {"IS_UU": 5, "IS_BI_SI": 2, "F_UD": 2}.get(s, 1):
            continue
        flag, expr = full["Dilbaz"][key]
        ref = "NA" if s in SINGLE else c["A"]
        rule = "nonempty array" if s in SINGLE else "any root = " + ref
        if s == "IS_BI_SI":
            rule += " or " + ref[:-2]
        examples.append([case_id, token, ref, rule, expr, flag])
    require(len(examples) == len(omitted) == 14, "Missing categories")
    write(out, "table4.tsv", "id input reference predicate archived_dilbaz_first_expression stored_pass", examples)
    write(out, "omitted.tsv", "id token historical_conditions reason", omitted)
    word_lists(out)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    main(parser.parse_args().output)
