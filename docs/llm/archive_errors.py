"""Audit recorded outcomes only. No external services, analyzers or inferred replacement scores."""
import argparse
import re
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

from archive_tables import ROOT, SINGLE, load, read, require, write

SYSTEMS = {"Dilbaz": "B", "Zemberek": "D", "TRMorph": "F", "SakOffline": "H",
           "GoogleAnalyzer": "J", "MorTur": "L"}
LISTS = {"F_VERB": ("fiil", ("bağırıl", "katıldır", "bağırış", "uçurlar")),
         "IS_NOUN_ADJ": ("isim", ("güzelsi", "evlerli", "tümüleri", "evki"))}
LOGS = {"Dilbaz": "Outputs/dilbaz-{}.tsv", "Zemberek": "Outputs/zemberek-{}.tsv",
        "GoogleAnalyzer": "Outputs/google-{}.tsv", "MorTur": "Outputs/mortur-{}3.tsv",
        "TRMorph": "TRMorph-{}.txt", "SakOffline": "sak-{}.txt"}


def normalize(value):
    return unicodedata.normalize("NFC", value.strip()).translate(str.maketrans("Iİ", "ıi")).lower()


def first_root(system, text):
    """Diagnostic prefix from the first displayed expression, never an all-candidate reconstruction."""
    if not text:
        return ""
    expr = re.sub(r" \(\d+ parses\)$", "", text)
    if system == "MorTur":
        return expr.split("<", 1)[0].split("{", 1)[0].strip()
    if system == "TRMorph":
        return expr.split("<", 1)[0]
    if system == "GoogleAnalyzer":
        word = expr.lstrip("(").strip()
        return word.split("[", 1)[0] if "[" in word else re.split(r"[+ ]", word)[0]
    if system == "SakOffline":
        match = re.search("'([^']+)'", expr)
        if not match:
            return ""
        stem = re.split(r"[\[\]+-]", match.group(1))[0]
        return re.sub(r"(?:\\x[0-9a-fA-F]{2})+", lambda x:
                      bytes.fromhex(x.group().replace("\\x", "")).decode("utf-8", "replace"), stem)
    return expr.split("+", 1)[0]


def classical(cases, out):
    systems = load([ROOT / "full-2026.xlsx"], SYSTEMS, cases.keys())
    subset = {key for key in cases if key[0] not in {"IS_OA", "IS_SD"}}
    systems.update(load([ROOT / "dilbaz-zemberek-itu-(IS_OA - IS_SD removed)-2026.xlsx"],
                        {"ITUWeb": "F"}, subset))
    require(len(subset) == 3870, "Changed ITU subset")
    standalone = load([ROOT / "dilbaz-mortur-deneme3-full-2026.xlsx"], {"MorTur": "D"}, cases.keys())
    require(standalone["MorTur"] == systems["MorTur"], "MorTur archives disagree")
    summary, markers, examples = [], [], []
    chosen = {"IS_UU:8", "IS_BI_SI:2", "F_SD:21", "IS_UD:3", "F_GUD:282", "F_GUD:585"}
    for system, records in systems.items():
        counts = defaultdict(Counter)
        for key, (flag, text) in records.items():
            group = key[0]
            cid, token, ref = cases[key]
            prefix = first_root(system, text)
            outcome = ("pass" if flag else "fail") + ("_shown" if text else "_blank")
            brace = system == "MorTur" and "{" in text.split("<", 1)[0]
            shorter = bool(ref and prefix and len(prefix) < len(ref) and ref.startswith(prefix))
            if brace and not flag and ref:
                diagnostic = re.sub(r"\{[^{}]*\}", "", text.split("<", 1)[0])
                markers.append([cid, token, ref, text, prefix, diagnostic, int(diagnostic == ref)])
            for scope in (group, "ALL", "WITHOUT_IS_OA"):
                if scope == "WITHOUT_IS_OA" and group == "IS_OA":
                    continue
                c = counts[scope]
                c[outcome] += 1
                c["brace_failure"] += int(brace and not flag)
                c["shorter_prefix"] += int(not flag and shorter)
                c["state_prefix"] += int(system == "MorTur" and not flag and shorter and "<STATE>" in text)
                c["n"] += 1
            if cid.endswith(":1") or cid in chosen:
                examples.append([cid, token, ref or "NA", system, text or "NA", prefix or "NA",
                                 normalize(prefix) if prefix else "NA", flag, outcome])
        for scope, c in counts.items():
            require(sum(c[k] for k in ("pass_shown", "pass_blank", "fail_shown", "fail_blank")) == c["n"], scope)
            summary.append([system, scope, c["n"], c["pass_shown"], c["pass_blank"], c["fail_shown"],
                            c["fail_blank"], c["brace_failure"], c["shorter_prefix"], c["state_prefix"]])
    write(out, "classical.tsv",
          "system scope n pass_shown pass_blank fail_shown fail_blank mortur_brace_failures fail_shorter_prefix mortur_shorter_with_state",
          summary)
    write(out, "matched-examples.tsv",
          "case_id token reference system first_display first_prefix normalized_prefix stored_pass recorded_outcome",
          sorted(examples))
    write(out, "mortur-markers.tsv",
          "case_id token reference first_display wrapper_prefix marker_removed_probe probe_equals_reference",
          sorted(markers))


def legacy_prompts(cases, out):
    expected = {key for key, (cid, _, _) in cases.items() if not cid.endswith(":1")}
    conditions = []
    for files in (sorted(ROOT.glob("llama-parse-only-batch-2026*.xlsx")),
                  [ROOT / "llama-parse-one-shot-2026-1.xlsx"], [ROOT / "llama-parse-few-shot-2026-1.xlsx"]):
        records = load(files, {"LlamaTurkish": "B"}, expected)["LlamaTurkish"]
        require(all(flag == bool(text) for flag, text in records.values()), "Unexpected expression flag")
        conditions.append(records)
    examples, counts = {}, defaultdict(Counter)
    for key, (cid, token, ref) in cases.items():
        if key not in expected:
            continue
        outputs = [records[key][1] for records in conditions]
        pattern = "".join("Y" if text else "N" for text in outputs)
        group = key[0]
        counts[group][pattern] += 1
        counts["ALL"][pattern] += 1
        if group != "IS_OA":
            counts["WITHOUT_IS_OA"][pattern] += 1
        examples.setdefault((group, pattern), [cid, token, ref or "NA", *[text or "NA" for text in outputs]])
    require(sum(counts["ALL"].values()) == 28886, "Wrong archived Llama denominator")
    write(out, "llama-patterns.tsv", "scope zero_one_few n",
          ([scope, pattern, n] for scope, c in counts.items() for pattern, n in sorted(c.items())))
    write(out, "llama-examples.tsv", "scope zero_one_few case_id token reference zero one few",
          ([*key, *value] for key, value in sorted(examples.items())))


def surface(out):
    samples, inventory = [], []
    for name, (suffix, tokens) in LISTS.items():
        with (Path("Datas") / name).open(encoding="utf-8-sig") as stream:
            forms = Counter(line.strip() for line in stream if line.strip())
        observed, selected, empty = set(), {}, set()
        with Path("Outputs", "DilbazWrapper_" + name + ".txt").open(encoding="utf-8-sig") as stream:
            for line in stream:
                if not line.strip():
                    continue
                token, count, first = line.rstrip("\r\n").split("\t", 2)
                require(token in forms and token not in observed, (name, token))
                observed.add(token)
                if int(count) == 0:
                    empty.add(token)
                if token in tokens:
                    selected[token] = [count, first or "NA"]
        require(len(selected) == len(tokens), "Missing selected word")
        for system, template in LOGS.items():
            log = Path("Results", template.format(suffix))
            failures = Counter()
            with log.open(encoding="utf-8-sig") as stream:
                for line in stream:
                    if line.strip() and line.strip() != "Wrapper\tWord":
                        failures[line.strip().split("\t")[-1]] += 1
            require(not (failures.keys() - forms.keys()), log)
            if system == "Dilbaz":
                require(failures.keys() == empty, "Dilbaz empty outputs and chosen log disagree")
            inventory.append([name, system, len(forms), len(observed), len(empty), len(failures),
                              sum(t in observed and t not in empty for t in failures),
                              sum(t in empty for t in failures), len(failures.keys()-observed), log.as_posix()])
            for token in tokens:
                samples.append([name, token, forms[token], *selected[token], system, failures[token]])
        for token in sorted(forms.keys() - observed):
            samples.append([name, token, forms[token], "MISSING", "NA", "Dilbaz", "NA"])
    write(out, "word-list-overlap.tsv",
          "list system distinct_inputs dilbaz_saved dilbaz_empty logged_types with_dilbaz_candidate with_dilbaz_empty without_dilbaz_record log",
          inventory)
    write(out, "word-list-examples.tsv",
          "list token occurrences dilbaz_count dilbaz_first log_system unparsed_log_rows", samples)


def main(out):
    cases = {}
    for sheet, row, cells in read(ROOT / "cases3.xlsx"):
        key = (sheet, cells["A"] + (" | " + cells["B"] if cells.get("B") else ""))
        require(key not in cases, key)
        token, ref = (cells["A"], "") if sheet in SINGLE else (cells["B"], cells["A"])
        cases[key] = (f"{sheet}:{row}", token, ref)
    require(len(cases) == 28900, "Changed benchmark")
    out.mkdir(parents=True, exist_ok=False)
    classical(cases, out)
    legacy_prompts(cases, out)
    surface(out)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    main(parser.parse_args().output)
