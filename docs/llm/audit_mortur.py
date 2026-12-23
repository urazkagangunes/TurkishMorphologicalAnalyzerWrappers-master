"""Reconcile archived MorTur HFST blocks with the two workbooks. No analyzer calls."""
import argparse
from collections import Counter, defaultdict
import csv
from hashlib import sha256
from pathlib import Path
import re

from archive_tables import ROOT, SINGLE, load, read, require, write


def lower_tr(word):
    return word.translate(str.maketrans("Iİ", "ıi")).lower()


def benchmark():
    groups = defaultdict(list)
    titles = set()
    for group, number, c in read(ROOT / "cases3.xlsx"):
        key = (group, c["A"] + (" | " + c["B"] if c.get("B") else ""))
        require(key not in titles, key)
        titles.add(key)
        token, ref = (c["A"], None) if group in SINGLE else (c["B"], c["A"])
        groups[group].append((f"{group}:{number}", token, ref, key))
    require(len(titles) == 28900 and len(groups) == 14, "Unexpected benchmark")
    saved = load([ROOT / "dilbaz-mortur-deneme3-full-2026.xlsx"], {"MorTur": "D"}, titles)["MorTur"]
    combined = load([ROOT / "full-2026.xlsx"], {"MorTur": "L"}, titles)["MorTur"]
    require(saved == combined, "MorTur workbook columns differ")
    return groups, saved


def locate(folder, groups):
    # Historical writeInputFileLF writes UTF-8 with no final newline.
    by_bytes = {"\n".join(row[1] for row in items).encode("utf-8"): group
                for group, items in groups.items()}
    found = {}
    for path in sorted(folder.glob("mortur-in-*.txt")):
        group = by_bytes.get(path.read_bytes())
        if group is None:
            continue
        require(group not in found, f"Multiple matching batches for {group}. Isolate one run.")
        found[group] = path
    require(set(found) == set(groups), f"Missing input batches: {set(groups) - set(found)}")
    return found


def parse_blocks(text, tokens):
    # Blank lines delimit HFST results. Repeated spellings remain separate occurrences.
    blocks = re.split(r"\n{2,}", text.rstrip("\n"))
    require(len(blocks) == len(tokens), f"{len(blocks)} output blocks for {len(tokens)} inputs")
    for pos, (block, token) in enumerate(zip(blocks, tokens), 1):
        if block == f"{token}\t{token}\t+?":
            yield []
            continue
        candidates = []
        for line in block.splitlines():
            fields = line.split("\t")
            require(len(fields) == 2 and fields[0] == token and "<" in fields[1]
                    and "+?" not in fields[1] and fields[1].strip() == fields[1],
                    f"Unrecognized output at position {pos}: {line!r}")
            candidates.append(fields[1])
        require(candidates, f"Empty output at position {pos}")
        yield candidates


def root(expr):
    """Original prefix extraction. Retained for checking the historical workbooks."""
    for delimiter in ("<", "{"):
        if expr.find(delimiter) > 0:
            expr = expr.split(delimiter, 1)[0]
    return expr.strip()


def projected_root(expr):
    """Independent audit of the source-backed stem symbols. No token or reference input."""
    literal = {"rT": "t", "rK": "k", "rÇ": "ç", "rP": "p", "E": "e",
               "rAI": "", "rAU": "", "rEİ": "", "rEÜ": ""}
    vowels = dict(zip("IİUÜ", "ıiuü"))

    def expand(match):
        key = match[1]
        if re.fullmatch(r"syn[IİUÜ]n|syn[IİU]v", key):
            return vowels[key[3]]
        if re.fullmatch(r"nc[IİUÜ]", key):
            return vowels[key[2]]
        require(key in literal, f"Unsupported symbol in {expr}")
        return literal[key]

    stem = expr.split("<", 1)[0].strip()
    stem = re.sub(r"(.)\1\{DOUB\}$", r"\1", stem)
    stem = re.sub(r"\{DOUB\}$", "", stem)
    bare = re.sub(r"\{([^{}]*)\}", expand, stem)
    require(bare and "{" not in bare and "}" not in bare, f"Invalid stem in {expr}")
    return bare


def decision(group, ref, analyses):
    if group in SINGLE:
        return bool(analyses)
    accepted = {ref, ref[:-2]} if group == "IS_BI_SI" else {ref}
    return any(root(a) in accepted for a in analyses)


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def extract(folder, groups, saved, dest):
    matched = locate(folder, groups)
    files, ledger, expressions = [], [], []
    for group, cases in groups.items():
        source = matched[group]
        output = source.with_name(source.name.replace("mortur-in-", "mortur-out-"))
        stderr = output.with_suffix(".txt.log")
        require(stderr.stat().st_size == 0, f"Inspect nonempty stderr for {group}")
        files.append([group, source.name, digest(source), output.name, digest(output), stderr.stat().st_size])
        tokens = [row[1] for row in cases]
        blocks = list(parse_blocks(output.read_text(encoding="utf-8"), tokens))
        pooled = defaultdict(list)
        for token, values in zip(tokens, blocks):
            pooled[token].extend(values)
        for (cid, token, ref, key), values in zip(cases, blocks):
            # MorTurWrapper at 5334401 grouped candidates by spelling inside each category.
            old = pooled[token]
            display = f"{old[0]} ({len(old)} parses)" if old else ""
            require((int(decision(group, ref, old)), display) == saved[key], f"Workbook mismatch: {cid}")
            passed = decision(group, ref, values)
            require(passed == bool(saved[key][0]), f"Pooling changed the decision: {cid}")
            ledger.append([cid, "CANDIDATES" if values else "+?", len(values), len(old), int(passed)])
            expressions.extend([cid, i, value] for i, value in enumerate(values, 1))
    write(dest, "batches.tsv", "group input_file input_sha256 output_file output_sha256 stderr_bytes", files)
    write(dest, "cases.tsv", "case_id raw_status raw_count workbook_count benchmark_pass", ledger)
    write(dest, "expressions.tsv", "case_id position expression", expressions)


def summarize(groups, saved, ledger, dest):
    with ledger.open(encoding="utf-8", newline="") as f:
        rows = list(csv.DictReader(f, delimiter="\t"))
    require(len(rows) == len(saved), "Wrong case count")
    records = iter(rows)
    counts = defaultdict(Counter)
    names, lower = {}, {}
    for group, cases in groups.items():
        for cid, token, ref, key in cases:
            row = next(records)
            flag, text = saved[key]
            n, k = int(row["raw_count"]), int(row["workbook_count"])
            unknown = row["raw_status"] == "+?"
            require(row["case_id"] == cid and int(row["benchmark_pass"]) == flag, cid)
            require(row["raw_status"] in {"+?", "CANDIDATES"} and k >= n >= 0, cid)
            require(unknown == (n == 0) == (k == 0) == (not text), cid)
            require((not flag) if unknown else text.endswith(f" ({k} parses)"), cid)
            for scope in [group, "ALL"] + ([] if group == "IS_OA" else ["WITHOUT_IS_OA"]):
                counts[scope].update(n=1, unknown=int(unknown), covered=int(not unknown), passed=flag,
                                     failed_with_candidates=int(bool(n) and not flag), raw_candidates=n,
                                     workbook_candidates=k, pooled_cases=int(n != k))
            if group == "IS_OA":
                require(token[0].isupper() and unknown and lower_tr(token) not in names, cid)
                names[lower_tr(token)] = (cid, token)
            elif token == lower_tr(token):
                require(token not in lower or lower[token][1] == row["raw_status"], cid)
                lower.setdefault(token, (cid, row["raw_status"], re.sub(r" \(\d+ parses\)$", "", text)))
    fields = "n unknown covered passed failed_with_candidates raw_candidates workbook_candidates pooled_cases"
    write(dest, "summary.tsv", "scope " + fields, ([g, *(c[k] for k in fields.split())] for g, c in counts.items()))
    write(dest, "casing.tsv", "name_id name lowercase_id lowercase lowercase_status lowercase_first",
          ([cid, name, lower[t][0], t, lower[t][1], lower[t][2] or "NA"]
           for t, (cid, name) in names.items() if t in lower))


def literal_check(path, cases, dest):
    # A textual diagnostic only. No lexc compilation or expansion of symbols.
    source = path.read_text(encoding="utf-8").split("LEXICON Root", 1)[1]
    tokens = {line.split()[0] for line in source.splitlines()
              if len(line.split()) >= 2 and not line.lstrip().startswith("!")}
    names = {t for _, t, _, _ in cases}
    write(dest, "lexicon.tsv", "words_sha256 names literal literal_multichar lowercase_literal",
          [[digest(path), len(names), len(names & tokens), sum(len(t) > 1 for t in names & tokens),
            sum(lower_tr(t) in tokens for t in names)]])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--raw", type=Path, help="Folder containing archived input, output and stderr files")
    mode.add_argument("--ledger", type=Path, help="Previously derived cases.tsv for offline aggregation")
    parser.add_argument("--lexicon", type=Path, help="Optional local MorTur words.lexc")
    args = parser.parse_args()
    groups, saved = benchmark()
    args.output.mkdir(parents=True, exist_ok=False)
    if args.raw:
        extract(args.raw, groups, saved, args.output)
    summarize(groups, saved, args.ledger or args.output / "cases.tsv", args.output)
    if args.lexicon:
        literal_check(args.lexicon, groups["IS_OA"], args.output)
