# MorTur root correction and paired rescoring

[Comparison workbook](archive/mortur-roots/tables.xlsx) · [14 categories](archive/mortur-roots/comparison.tsv) · [224 changed decisions](archive/mortur-roots/changedcases.tsv) · [All 28,900 case IDs](archive/mortur-roots/casescores.tsv)

The original Java adapter stopped at the opening brace in a stem such as `kita{rP}`. It returned *kita* for *kitabı*. The [revised extractor](../../src/main/java/Wrappers/MorTur/MorTurSegmenter.java) maps the marker to *p* and returns *kitap*. We replayed all archived candidates with both extraction methods. No analyzer or model was run. The input spellings, references, native expressions, candidate order, [scoring predicates](scoring.md) and historical workbooks stayed fixed.

## Results for the manuscript

| Measure | Denominator | Historical | Revised |
| --- | ---: | ---: | ---: |
| Candidate coverage | 28,900 cases | 5,026 (17.39%) | 5,026 (17.39%) |
| Benchmark pass, micro | 28,900 cases | 1,657 (5.73%) | 1,881 (6.51%) |
| Benchmark pass, macro | 14 categories | 16.01% | 34.20% |
| Benchmark pass, IS_OA | 19,060 cases | 0 (0%) | 0 (0%) |
| Benchmark pass, excluding IS_OA | 9,840 cases | 1,657 (16.84%) | 1,881 (19.12%) |
| First-candidate bare-form recovery | 8,239 referenced cases | 1,270 (15.41%) | 1,479 (17.95%) |
| Any-candidate bare-form recovery | 8,239 referenced cases | 1,317 (15.98%) | 1,541 (18.70%) |

Correcting the extraction of roots affected [989 candidates](archive/mortur-roots/rootchanges.tsv) across 313 cases. It turned 224 failures into passes and no passes into failures. The increase of 0.78 percentage points in pooled benchmark pass is attributable to the interpretation of existing outputs. Of the gains, 209 came from the first candidate and 15 required a later candidate. Of the 313 affected cases, 17 already passed and 72 still failed. The unparsed count stayed at 23,874, including every proper name. Among the 5,026 cases with candidates, 3,145 still failed the benchmark.

The largest gains occurred in IS_UD (0 to 117 of 176), IS_SD (26 to 90 of 5,970) and IS_ST (4 to 21 of 38). The [macro-average](archive/mortur-roots/averages.tsv) gives every category equal weight. F_GUDO alone contributes 7.14 percentage points of the macro increase because both of its two cases changed from fail to pass. This small group cannot establish broad performance. The [reference-based measures](archive/mortur-roots/metrics.tsv) evaluate bare-form recovery. Neither POS nor suffix correctness was independently assessed.

## Interpretation of stem symbols

The mapping uses the lexical segment before the first `<`. It reads the entire segment from left to right, including text after each marker, and ignores subsequent tags. It never reads a benchmark reference, token or category. The [local MorTur source revision](https://github.com/berkeozenc/MorTur/tree/f74b32c07c30294a5ee78ef4d34112bd1641dd1d) defines 22 brace symbols in `words.lexc`. Nineteen occur in the saved stems. The historical transducer binary was not fingerprinted at capture time.

| Symbols | Bare-form projection in matching order | Source or convention |
| --- | --- | --- |
| `rP`, `rT`, `rK`, `rÇ` | p, t, k, ç | `changeRCons.twol` |
| `synIn`, `synİn`, `synUn`, `synÜn` | ı, i, u, ü | `penult.twol` |
| `synIv`, `synİv`, `synUv` | ı, i, u | `penult.twol` |
| `ncI`, `ncİ`, `ncU`, `ncÜ` | ı, i, u, ü | `Iyor.twol`. The last two were absent from the archived stems. |
| `E` | e | `Iyor.twol` |
| `rEİ`, `rEÜ`, `rAI`, `rAU` | Empty string, retaining surrounding letters | `changeI.twol` |
| `DOUB` | Remove the terminal marker and reduce a repeated final letter to one. Preserve a single letter. | Adapter convention based on `words.lexc`, described below |
| `synÜv` | Unavailable | Declared only. No entry or corresponding rule was found in this revision. |

Unknown or malformed markers leave the extracted root unavailable. The native candidate remains available for coverage and inspection. Examples of multiple or medial markers include `kay{synIn}{rP}` → *kayıp* and `ağ{synIn}z` → *ağız*.

We treat `DOUB` separately. The rule file `doub.twol` maps the marker to zero and contains a context-specific deletion rule for *f*. We introduced the final-letter reduction as a bare-form convention. Of 50 marked source entries, 49 have a repeated final character and 48 of those have a literal single-final counterpart in the lexicon. For instance, `hakk{DOUB}` yields *hak* and `af{DOUB}` yields *af*. Retaining the historical prefix on all candidates with this marker gives 1,865 passes. Thus 16 of the 224 gains depend on this convention.

The mapping was developed after inspecting errors and a [60-input diagnostic](mortur-probe.md). As an overlap check, we removed the 41 cases matching any diagnostic spelling from a separate calculation. On the remaining 28,859 cases the historical and revised counts were 1,654 and 1,867, respectively. This leaves 213 gains. The main results use all inputs. This retrospective check provides no independent linguistic validation.

## Reproduction

The [code revision](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/commit/82da80d60149e61ade5f2a89ac4e0456081fa4d9) includes all required data. Run from the repository root with a fresh output directory. Maven requires the usual project dependencies. The second command uses the Python standard library.

```sh
mvn compile exec:java "-Dexec.args=--mortur-rescore target/mortur-check"
python -B docs/llm/check_mortur_rescore.py target/mortur-check
```

1. The [Java replay](../../src/main/java/MorTurRescore.java) checks the workbook SHA-256, the archived [case ledger](archive/mortur/cases.tsv) and all [22,601 ordered expressions](archive/mortur/expressions.tsv). It reassembles the HFST response blocks, including explicit unknowns, and verifies all 14 input and output pairs against the [batch digests](archive/mortur/batches.tsv). Every recomputed historical pass must agree with the ledger. The two *uluyor* occurrences each retain their own four candidates.
2. The replay writes six TSVs and a workbook with five sheets. The complete case ledger stays in TSV. `ChangedCases` identifies the candidate responsible for each gain or loss, using one-based positions. `RootChanges` also includes candidates whose revised root did not affect the decision.
3. The [second implementation](check_mortur_rescore.py) verifies the decisions against two historical workbooks, repeats the projection in Python, checks all candidate changes and reproduces the two sensitivity counts above. It uses the same evidence and conventions.
4. To rebuild the ordered expression table directly from the original files, follow the [raw archive audit](mortur-audit.md). Use the historical code revision for resuming jobs created before the change. A new MorTur job uses the revised extractor. Existing journals retain their recorded roots.
