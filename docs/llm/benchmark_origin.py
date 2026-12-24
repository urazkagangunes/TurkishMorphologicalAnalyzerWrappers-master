"""Audit existing benchmark evidence only. No generation, analyzer or inference calls."""
import argparse
from collections import Counter, defaultdict
import csv
import hashlib
from pathlib import Path
import re
import unicodedata
import xml.etree.ElementTree as ET
import zipfile

from archive_tables import ROOT, SINGLE, read, require, write

HERE = Path(__file__).parent
ARCHIVE = HERE / "archive" / "origin"
EARLY = "8b006a40598485c9c089aea6162cba0384e4021028cce95742952459b24dcac0"
CURRENT = "bad25bd325a02a28c5d8558b1c8514a56275877708b574c63665e1ff3f3aed33"
FROZEN = "9de3ed1b9853d643b77d555877251ed4ede66736667621ae45cac46b9ec24ca7"
SYSTEMS = ("Dilbaz", "Zemberek", "TRMorph", "SakOffline")
EXTRA = ("GoogleAnalyzer", "MorTur")
SKIP_ITU = {"IS_OA", "IS_SD"}
ITU = "dilbaz-zemberek-itu-(IS_OA - IS_SD removed)-2026.xlsx"


def table(path):
    with path.open(encoding="utf-8", newline="") as stream:
        return list(csv.DictReader(stream, delimiter="\t"))


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def text_sha(path):
    return hashlib.sha256(path.read_bytes().replace(b"\r\n", b"\n")).hexdigest()


def normalize(word):
    return unicodedata.normalize("NFC", word.strip()).translate(str.maketrans("Iİ", "ıi")).lower()


def inputs(filename):
    data = {}
    for group, i, cells in read(ROOT / filename):
        ref, form = cells["A"], cells.get("B")
        key = group, ref + (" | " + form if form else "")
        require(key not in data, f"Duplicate case title: {key}")
        data[key] = (f"{group}:{i}", form or ref, ref if form else "")
    return data


def load_results(file, systems, keys):
    """Verify the complete ordered list of case labels and the physical result rows."""
    values = {s: {} for s in systems}
    cols = list("BDFHJL")[:len(systems)]
    order = iter(keys)
    for group, i, cells in read(ROOT / file):
        if i == 1:
            require([cells[c] for c in cols] == list(systems), (file, group, cells))
            continue
        key = group, cells["A"]
        require(next(order, None) == key and i == int(keys[key][0].split(":")[1])+1, (file, i, key))
        for s, col in zip(systems, cols):
            require(cells[col] in {"0", "1"}, (file, key, col))
            values[s][key] = int(cells[col]), cells.get(chr(ord(col)+1), "")
    require(next(order, None) is None, f"Missing cases in {file}")
    return values


def display(value):
    if not value:
        return "", 0
    m = re.fullmatch(r"(.*) \((\d+) parses\)", value, re.S)
    require(m is not None, value[:80])
    return m[1], int(m[2])


def compare(a, b, keys):
    stats = Counter()
    for k in keys:
        old, x = a[k]
        new, y = b[k]
        stats.update(n=1, previous=old, current=new, gains=new > old, losses=old > new)
        if x != y:
            ex, nx = display(x)
            ey, ny = display(y)
            stats.update(display_changed=1, expr_changed=ex != ey, count_changed=nx != ny)
    return [stats[f] for f in COUNTS.split()]


COUNTS = "n previous current gains losses display_changed expr_changed count_changed"


def historical(cases, subset, out):
    early = load_results("cases3-results-v1.xlsx", SYSTEMS, cases)
    old = load_results("acl19-results-withoutituws.xlsx", SYSTEMS, cases)
    old["ITUWeb"] = load_results("cases3-results-ituv1.xlsx", ("Dilbaz", "Zemberek", "ITUWeb"), subset)["ITUWeb"]
    current = load_results("full-2026.xlsx", SYSTEMS + EXTRA, cases)
    current["ITUWeb"] = load_results(ITU, ("Dilbaz", "Zemberek", "ITUWeb"), subset)["ITUWeb"]
    published = {r["group"]: r for r in table(HERE / "ranlp2019-table15.tsv")}
    categories = list(dict.fromkeys(k[0] for k in cases))
    detailed, paired, diff, examples = [], [], [], []
    for s in old:
        all_keys = subset if s == "ITUWeb" else cases
        for group in categories + ["SUBTOTAL", "OVERALL"]:
            if s == "ITUWeb" and group in SKIP_ITU | {"OVERALL"}:
                continue
            sel = (subset if group == "SUBTOTAL" else all_keys if group == "OVERALL"
                   else [k for k in all_keys if k[0] == group])
            expected = published[group]
            require(len(sel) == int(expected["n"]), (group, len(sel)))
            delta = compare(old[s], current[s], sel)
            baseline = sum(early[s][k][0] for k in sel) if s != "ITUWeb" else "NA"
            detailed.append([s, group, len(sel), expected[s], baseline, delta[1], delta[2]])
            paired.append([s, group, *delta])
        seen = set()
        for k in all_keys:
            cid, word, ref = cases[k]
            a, x = old[s][k]
            b, y = current[s][k]
            if s in early and early[s][k][0] != a:
                diff.append([s, cid, word, ref or "NA", early[s][k][0], a, b])
            if x != y or a != b:
                event = ("gain" if b > a else "loss" if a > b else
                         "expression" if display(x)[0] != display(y)[0] else "count_only")
                if (event, k[0]) not in seen:
                    seen.add((event, k[0]))
                    examples.append([s, cid, word, ref or "NA", event, a, b, x or "NA", y or "NA"])
    write(out, "table15-crosswalk.tsv", "system scope n published cases3_v1 archive_2019 archive_2026", detailed)
    write(out, "paired.tsv", "system scope " + COUNTS, paired)
    write(out, "early-changes.tsv", "system id surface reference cases3_v1 archive_2019 archive_2026", diff)
    write(out, "examples.tsv", "system id surface reference event old_flag new_flag old_display new_display", examples)
    links = []
    for file, names, domain in [
            ("cases3-results-v2.xlsx", ("Dilbaz",), subset),
            ("dilbaz-results-only-2025.xlsx", ("Dilbaz",), cases),
            ("dilbaz-results-only-2026.xlsx", ("Dilbaz",), cases),
            ("dilbaz-zemberek-2026.xlsx", ("Dilbaz", "Zemberek"), cases),
            ("dilbaz-trmoprh-2026.xlsx", ("Dilbaz", "TRMorph"), subset),
            ("dilbaz-Sak-2026.xlsx", ("Dilbaz", "SakOffline"), cases),
            ("dilbaz-google-deneme2-full-2026.xlsx", ("Dilbaz", "GoogleAnalyzer"), cases),
            ("dilbaz-mortur-deneme3-full-2026.xlsx", ("Dilbaz", "MorTur"), cases),
            (ITU, ("Dilbaz", "Zemberek", "ITUWeb"), subset)]:
        local = load_results(file, names, domain)
        for s in names:
            if s != "ITUWeb":
                links.append([file, s, *compare(local[s], current[s], domain)])
    write(out, "standalone.tsv", "source system " + COUNTS, links)
    return old, current


def check_sak(cases, stored, out):
    """Reproduce the initial commit's last-slot behavior without querying a system."""
    files = ROOT.parent / "Sak"
    lines = (files / "Cases1.txt").read_text(encoding="utf-8-sig").splitlines()
    blocks = (files / "Cases1-parsed.txt").read_text(encoding="utf-8-sig").rstrip("\n").split("\n\n")
    require([block.splitlines()[0] for block in blocks] == lines, "Sak token order")
    raw = {word: block.splitlines()[1:] for word, block in zip(lines, blocks)}
    counts = defaultdict(Counter)
    missing = []
    for k, (cid, t, ref) in cases.items():
        analyses = raw.get(t, [])
        flag, cell = stored[k]
        expected = f"{analyses[-1]} ({len(analyses)} parses)" if analyses else ""
        require(expected == cell, f"Sak display {cid}")
        if not analyses:
            passed = False
        elif k[0] in SINGLE:
            passed = True
        else:
            stem = re.split(r"[\[\]+-]", analyses[-1].split("'")[1])[0]
            for char in "çüşığâö":
                stem = stem.replace(str(char.encode())[2:-1], char)
            passed = stem == ref or (k[0] == "IS_BI_SI" and stem == ref[:-2])
        require(passed == bool(flag), f"Sak decision {cid}")
        if t not in raw:
            missing.append([cid, t, ref or "NA", flag])
        for scope in (k[0], "ALL"):
            counts[scope].update(n=1, absent=t not in raw, empty=t in raw and not analyses,
                                 positive=bool(analyses), multi=len(analyses) > 1,
                                 first_diff=bool(analyses) and analyses[0] != analyses[-1], passed=flag)
    names = "n absent empty positive multi first_diff passed"
    write(out, "sak-source.tsv", "scope " + names,
          ([g, *(c[f] for f in names.split())] for g, c in counts.items()))
    write(out, "sak-unavailable.tsv", "id token reference archived_pass", missing)


def members(args, cases):
    if not args.early and not args.current:
        require(text_sha(ARCHIVE / "cases.tsv") == FROZEN, "Changed membership data")
        return table(ARCHIVE / "cases.tsv")
    require(args.early and args.current, "Supply both the historical dictionary and current membership file")
    require(sha(args.early) == EARLY and sha(args.current) == CURRENT, "Unexpected lexical inputs")
    lex = defaultdict(set)
    for line in args.early.read_text(encoding="utf-8-sig").splitlines():
        if line.strip():
            word, *flags = line.split()
            lex[normalize(word)].update(flags)
    data = table(args.current)
    for ((group, _), (_, _, ref)), row in zip(cases.items(), data):
        key = row["key"]
        flag = "IS_B_SI" if group == "IS_BI_SI" else group
        row.update(early=str(int(key in lex)),
                   early_flag=str(int(flag in lex.get(key, ()))) if ref else "NA")
    for group in sorted({k[0] for k in cases} - {"IS_BILES"}):
        flag = "IS_B_SI" if group == "IS_BI_SI" else group
        keys = {word for word, flags in lex.items() if flag in flags}
        sample = [r["key"] for r in data if r["case_id"].startswith(group + ":")]
        hits = sum(key in keys for key in sample)
        print(f"{flag}: {len(keys)} dictionary keys, {hits}/{len(sample)} matching workbook rows")
    return data


def lexical(args, cases, current, out):
    data = members(args, cases)
    require(len(data) == len(cases), "Incomplete membership table")
    fields = "case_id token reference unit key early early_flag dilbaz dilbaz_flag zemberek"
    matched = defaultdict(list)
    rows = []
    for (k, (cid, token, ref)), record in zip(cases.items(), data):
        word = record["key"]
        require(cid == record["case_id"] and word == normalize(ref or token), cid)
        require(record["unit"] == ("reference" if ref else "surface"), cid)
        record.update(token=token, reference=ref or "NA")
        rows.append([record[f] for f in fields.split()])
        scope = "REFERENCED" if ref else k[0] + "_SURFACE"
        membership = {("1", "1"): "both", ("1", "0"): "Dilbaz_only",
                      ("0", "1"): "Zemberek_only", ("0", "0"): "neither"}
        bucket = membership[record["dilbaz"], record["zemberek"]]
        for name in ([scope, k[0]] if ref else [scope]):
            for part in ["all", bucket]:
                matched[name, part].append((word, current["Dilbaz"][k][0], current["Zemberek"][k][0]))
    write(out, "cases.tsv", fields, rows)
    summary = []
    for (name, part), group in matched.items():
        n = len(group)
        d = sum(a for _, a, _ in group)
        z = sum(b for _, _, b in group)
        summary.append([name, part, n, len(set(r for r, _, _ in group)), d, f"{100*d/n:.4f}",
                        z, f"{100*z/n:.4f}", f"{100*(d-z)/n:.4f}"])
    write(out, "shared.tsv", "scope inventory n unique_keys Dilbaz_pass Dilbaz_pct Zemberek_pass Zemberek_pct gap_pp",
          summary)
    return data


def retention(cases, lookup, old, current, out):
    """Measure joint changes without inferring which lexicon produced an old pass."""
    strata = defaultdict(list)
    for k, row in zip(cases, lookup):
        if row["unit"] != "reference":
            continue
        require(row["early_flag"] == "1", f"Unexpected historical flag for {row['case_id']}")
        status = ("key_absent" if row["dilbaz"] == "0" else
                  "flag_absent" if row["dilbaz_flag"] == "0" else "flag_present")
        for name in ("REFERENCED", k[0]):
            for part in ("all", status):
                strata[name, part].append(k)
    write(out, "retention.tsv", "scope current_dictionary " + COUNTS,
          ([name, part, *compare(old["Dilbaz"], current["Dilbaz"], keys)]
           for (name, part), keys in strata.items()))


def inventory(cases, membership, out):
    previous = inputs("cases1.xlsx")
    changes = []
    for direction, a, b in (("earlier_only", previous, cases), ("current_only", cases, previous)):
        for key, (cid, token, ref) in a.items():
            if key not in b and key[0] != "IS_BILES":
                changes.append([direction, cid, token, ref or "NA"])
    # IS_BILES changed from paired records to surface-only. Compare spellings here.
    for a, b, direction in [(previous, cases, "earlier_only"), (cases, previous, "current_only")]:
        forms = {v[1] for k, v in b.items() if k[0] == "IS_BILES"}
        for k, (cid, token, ref) in a.items():
            if k[0] == "IS_BILES" and token not in forms:
                changes.append([direction, cid, token, ref or "NA"])
    compound_refs = {v[2] for k, v in previous.items() if k[0] == "IS_BILES"}
    write(out, "case-history.tsv", "scope physical_id token reference cases1_compound_reference",
          ([side, cid, t, ref, int(ref in compound_refs) if ref != "NA" else "NA"]
           for side, cid, t, ref in changes))
    summary = []
    for g in list(dict.fromkeys(k[0] for k in cases)) + ["ALL"]:
        rows = [r for r in membership if g == "ALL" or r["case_id"].split(":")[0] == g]
        old = {k: v for k, v in previous.items() if g == "ALL" or k[0] == g}
        token = [r["token"] for r in rows]
        refs = [r["reference"] for r in rows if r["unit"] == "reference"]
        def hits(field):
            return sum(r[field] == "1" for r in rows if r["unit"] == "reference") if refs else "NA"
        summary.append([g, len(old), len(rows), f"{100*len(rows)/len(cases):.4f}", len(set(token)),
                        len(refs), len(set(refs)), len(old.keys() & cases.keys()),
                        hits("early"), hits("early_flag"), hits("dilbaz"), hits("dilbaz_flag"), hits("zemberek"),
                        *[sum(t.endswith(ending) for t in token) for ending in
                          (("lar", "ler"), ("ları", "leri"), ("ı", "i", "u", "ü"), "yor")]])
    write(out, "inventory.tsv", "scope cases1_n n share_pct distinct_surfaces referenced distinct_references "
          "identical_cases1_keys early_hits early_flag_hits dilbaz_hits dilbaz_flag_hits zemberek_hits "
          "ends_lar_ler ends_lari_leri ends_high_vowel ends_yor", summary)


def manifest(out):
    files = ["cases1.xlsx", "cases3.xlsx", "cases3-results-v1.xlsx", "cases3-results-v2.xlsx",
             "dilbaz-results-only-2025.xlsx", "acl19-results-withoutituws.xlsx",
             "cases3-results-ituv1.xlsx", "full-2026.xlsx", "dilbaz-results-only-2026.xlsx",
             "dilbaz-zemberek-2026.xlsx", "dilbaz-trmoprh-2026.xlsx", "dilbaz-Sak-2026.xlsx",
             "dilbaz-google-deneme2-full-2026.xlsx", "dilbaz-mortur-deneme3-full-2026.xlsx", ITU]
    evidence = []
    for name in files:
        path = ROOT / name
        with zipfile.ZipFile(path) as z:
            info = ET.fromstring(z.read("docProps/core.xml"))
            evidence.append([path.as_posix(), sha(path), info.findtext("{*}created") or "NA",
                             info.findtext("{*}modified") or "NA"])
    for name in ["Cases1.txt", "Cases1-parsed.txt"]:
        path = ROOT.parent / "Sak" / name
        evidence.append([path.as_posix(), text_sha(path), "NA", "NA"])
    write(out, "sources.tsv", "file sha256 created_metadata modified_metadata", evidence)


def main(args):
    cases = inputs("cases3.xlsx")
    subset = {k: v for k, v in cases.items() if k[0] not in SKIP_ITU}
    require((len(cases), len(subset)) == (28900, 3870), "Unexpected benchmark size")
    require(sha(ROOT / "cases3.xlsx") == "078219114218a55cafe091eba7d07c1d2b6dbb40ca1faa0ee884a2089c45dd30",
            "Different benchmark revision")
    out = args.output
    out.mkdir(parents=True, exist_ok=False)
    manifest(out)
    old, current = historical(cases, subset, out)
    check_sak(cases, current["SakOffline"], out)
    lookup = lexical(args, cases, current, out)
    retention(cases, lookup, old, current, out)
    inventory(cases, lookup, out)
    print(f"Checked {len(cases)} cases, {len(subset)} in the matched ITU subset")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--early", type=Path, help="Pinned Starlang turkish_dictionary.txt from September 2018")
    parser.add_argument("--current", type=Path, help="membership.tsv from --benchmark-lexicons")
    main(parser.parse_args())
