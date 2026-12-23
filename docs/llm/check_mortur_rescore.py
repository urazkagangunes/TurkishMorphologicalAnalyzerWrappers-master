"""Independently check the Java case decisions against the archived expressions and workbooks."""
import argparse
from collections import Counter, defaultdict
import csv
from pathlib import Path

from archive_tables import SINGLE, require
from audit_mortur import benchmark, decision, projected_root, root

ARCHIVE = Path(__file__).parent / "archive"


def rows(path):
    with path.open(encoding="utf-8", newline="") as stream:
        yield from csv.DictReader(stream, delimiter="\t")


def verify(folder):
    groups, saved = benchmark()
    probe = {r["token"] for r in rows(ARCHIVE / "mortur-probe/cases.tsv")}
    native = defaultdict(list)
    for row in rows(ARCHIVE / "mortur/expressions.tsv"):
        candidates = native[row["case_id"]]
        require(len(candidates) + 1 == int(row["position"]), row)
        candidates.append(row["expression"])
    scores = rows(folder / "casescores.tsv")
    changes = rows(folder / "changedcases.tsv")
    projections = rows(folder / "rootchanges.tsv")
    totals = Counter()
    for group, items in groups.items():
        for cid, token, ref, key in items:
            exprs = native.pop(cid, [])
            old = decision(group, ref, exprs)
            require(old == bool(saved[key][0]), f"Original workbook mismatch at {cid}")
            roots = [projected_root(a) for a in exprs]
            original = [root(a) for a in exprs]
            accepted = {ref, ref[:-2]} if group == "IS_BI_SI" else {ref}

            def passed(forms):
                return bool(forms) if group in SINGLE else bool(accepted.intersection(forms))

            new = passed(roots)
            conservative = passed([before if "{DOUB}" in a.split("<")[0] else after
                                   for a, before, after in zip(exprs, original, roots)])
            row = next(scores)
            require((row["case_id"], row["token"], row["reference"], int(row["candidates"])) ==
                    (cid, token, ref or "NA", len(exprs)), cid)
            for column, flag in (("old_pass", old), ("new_pass", new), ("changed_root", original != roots)):
                require(row[column] == str(flag).lower(), (cid, column))
            for i, (a, before, after) in enumerate(zip(exprs, original, roots), 1):
                if before != after:
                    require(list(next(projections).values()) == [cid, token, str(i), a, before, after], cid)
            if new != old:
                first = next(i for i, r in enumerate(roots if new else original) if r in accepted)
                require(list(next(changes).values()) == [cid, token, ref, "GAIN" if new else "LOSS",
                        str(first + 1), exprs[first], original[first], roots[first]], cid)
            totals.update(n=1, covered=bool(exprs), candidates=len(exprs), old=old, new=new,
                          gains=new and not old, losses=old and not new, without_DOUB_collapse=conservative)
            if token not in probe:
                totals.update(outside_probe=1, outside_old=old, outside_new=new)
    require(not native and all(next(it, None) is None for it in (scores, changes, projections)), "Extra rows")
    print(dict(totals))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    verify(parser.parse_args().folder)
