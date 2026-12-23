# MorTur casing and root extraction check

On 23 December 2026 we submitted one batch of 60 distinct spellings to the installed MorTur analyzer via the existing Java wrapper. The purpose was to distinguish lookup failures from representation loss during root extraction. This small diagnostic has no effect on the 28,900-case benchmark or its published scores.

| Input group | Inputs | At least one candidate | Explicit `+?` | Exact reference among extracted roots |
| --- | ---: | ---: | ---: | ---: |
| Original proper names | 20 | 0 | 20 | NA |
| Same names in Turkish lowercase | 20 | 10 | 10 | NA |
| Noun forms | 10 | 7 | 3 | 2 |
| Verb forms | 10 | 9 | 1 | 5 |

The [input plan](mortur-probe-inputs.tsv) fixes the spellings, IDs and reference forms. The 20 IS_OA items include four earlier casing examples and a selection of personal and geographical names. We paired each with its Turkish lowercase spelling, preserving dotted and dotless I. The noun and verb groups each contain three simple controls with investigator-specified roots and seven benchmark forms selected to probe alternations. The groups describe the intended readings. They provide no independent gold annotation of POS or features.

## Interpretation

* The [60 outcomes](archive/mortur-probe/cases.tsv) include 34 explicit unknowns and 26 covered inputs. All 51 candidate expressions were present in the Java output in the same order as in the [raw HFST responses](archive/mortur-probe/responses.json). No input was skipped. The error log was empty.
* Uppercase *Ankara*, *İzmir* and *İstanbul* received `+?`. Lowercase *ankara*, *izmir* and *istanbul* received nominal analyses. Both variants of *Ayşe* and *Mehmet* received `+?`. Lowercasing can expose other readings. For example, *türkiye* returned `türki<NOM><Num:Sg><Poss:No><Case:Dat>`. This count measures candidate presence. It cannot establish proper-name identification. The 10/20 result is specific to these selected names.
* Among the 20 noun and verb spellings, *çiçeği*, *kalbi*, *ahengi* and *affediyor* had no candidates. Seven others had a matching root and nine had candidates but no matching root. The [historical Java extractor](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/blob/836dd0cc9df979ff9f1e030012e959d3e1f292c5/src/main/java/Wrappers/MorTur/MorTurSegmenter.java) cut the stem at the first opening brace, losing information needed to reconstruct these nine bare forms.
* The [archive comparison](archive/mortur-probe/archive.tsv) found 38 of the 60 spellings in 41 historical cases. All 41 ordered lists agree, including empty lists for explicit unknowns. The spellings *diyor*, *yiyor* and *kadri* each occur twice in the historical data. This agreement concerns only the overlapping cases.

## Inspecting the marked stems

The following substitutions are a post-hoc check confined to marked stems in the nine mismatches. The [full diagnostic table](archive/mortur-probe/markers.tsv) retains the original root and separate reconstructed form. We used the bare-form correspondences in the installed MorTur rule files at [source revision f74b32c](https://github.com/berkeozenc/MorTur/tree/f74b32c07c30294a5ee78ef4d34112bd1641dd1d).

| Rule file | Marker and diagnostic substitution | Observed stem | Java root | Reconstructed form |
| --- | --- | --- | --- | --- |
| changeRCons.twol | `{rP}` → p | `kita{rP}` | kita | kitap |
| changeRCons.twol | `{rT}` → t | `gi{rT}` | gi | git |
| penult.twol | `{synIn}` → ı | `ağ{synIn}z` | ağ | ağız |
| penult.twol | `{synUn}` → u | `bur{synUn}n` | bur | burun |
| penult.twol | `{synIv}` → ı | `ay{synIv}r` | ay | ayır |
| Iyor.twol | `{E}` → e | `d{E}`, `y{E}` | d, y | de, ye |
| changeI.twol | `{rEÜ}` → empty string | `alko{rEÜ}l` | alko | alkol |

Both *kitaplar* and *kitabı* have the same marked stem. In all nine cases at least one reconstructed form matches the supplied reference. This check used the observed mismatches to select the symbols. Generalizing these substitutions requires independent validation on further forms. A subsequent [offline rescoring](mortur-roots.md) changed how the production wrapper extracts a root. The original capture below preserves the earlier decisions. New live captures record the revised root policy as `projected-v1`.

## Reproduction

Run from the repository root. The offline command uses Python 3 and the standard library to validate token order, explicit unknowns, every saved candidate and every extracted root. It rebuilds `cases.tsv` and `markers.tsv` in a fresh directory.

```sh
python -B docs/llm/mortur_probe.py target/mt-replay --replay docs/llm/archive/mortur-probe/responses.json
```

To also produce `archive.tsv`, append `--archive ../../MorTur` with the [original local batch files](mortur-audit.md). The following separate command makes one live call with the checked-out wrapper. To run the original version, use revision `836dd0c`. It requires Windows, Python 3, a JDK and a standalone launcher using the installed HFST transducer. The script copies the launcher into a fresh directory before compiling and running the [explicit Java probe](../../src/test/java/MorTurProbe.java). Normal Maven tests never start this probe.

```sh
python -B docs/llm/mortur_probe.py target/mt-live --launcher ../../MorTur/MorTurLauncher.bat
```

We used the production wrapper at repository revision `9b61065`, Temurin 21.0.10 and HFST package `3.16.0-5build4` on WSL Ubuntu. The launcher calls `hfst-optimized-lookup` with UTF-8 input. The single Java `Analyze` call took 0.582 s including launcher startup and file handling, excluding compilation and reporting. This is a single observation.

| Artifact | SHA-256 |
| --- | --- |
| analyze.ol | `e935e5b9c63c021a22e5a3a7a2c41d4ed34b099c0cee84a285562bee5b5821de` |
| MorTurLauncher.bat | `003dcf60219e983f0e49131e70de28dc815f1a111d0d44bad4bb0e9672a3887f` |
| Input tokens joined by LF without a trailing newline | `d38ba489b4c6fc839a8b2ea382eade9d72cb82693961c2cb5b39cd782a3c97d1` |
| HFST stdout, the UTF-8 bytes of the JSON `hfst` field | `bfec80e19e93c52a9c38bd24da8cd20cf2b154315cbb7230a03fdc472f32dc6a` |
