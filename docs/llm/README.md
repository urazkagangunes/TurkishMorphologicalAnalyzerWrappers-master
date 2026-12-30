# Reproducing the Turkish morphology LLM check

The published check uses commit [a2125e1](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/commit/a2125e184b95dd5a49197a655d26da677f290f7a) on `revision/llm`. It sends **one** out-of-benchmark request per model with the same token, `çiçekler`, and the same `FEW_A` condition. It tests transport, generation, JSON and the notation validator. A single response provides no estimate of accuracy, throughput or prompt stability.

## Reproduce the check

Use the repository root, Git, JDK 17, Maven 3.9 and an Ollama server at `127.0.0.1:11434`. The recorded check used Temurin 17.0.16 and Ollama 0.40.21 on Windows with a GTX 1660 Ti (6 GiB VRAM). Check the full model digests against the manifests below. A tag can change. The three GGUF packages use Q4_K_M weight quantization. This label alone does not specify the arithmetic precision of every kernel.

| Model | Ollama tag | Recorded manifest and template |
| --- | --- | --- |
| Meta Llama 3.1 8B Instruct | `llama3.1:8b` | [Llama](smoke/llama/manifest.json) |
| Qwen3 4B Instruct 2507 | `qwen3:4b-instruct` | [Qwen](smoke/qwen/manifest.json) |
| Cohere Aya Expanse 8B, multilingual chat | `aya-expanse:8b` | [Aya](smoke/aya/manifest.json) |

The archived [Llama](smoke/llama/predictions.jsonl), [Qwen](smoke/qwen/predictions.jsonl) and [Aya](smoke/aya/predictions.jsonl) responses each returned `çiçek+NOUN+A3PL+PNON+NOM` with `done_reason=stop`. The offline tests decode these three records again, compare the extracted expressions and roots with the saved values, and compare the exported prompts against the Java implementation.

Run these commands in a checkout that contains this guide. The linked commit fixes the source used to generate the included predictions. Later documentation commits add the records and summary script. Use a fresh output directory for each run.

```sh
mvn test
ollama list
mvn compile exec:java "-Dexec.args=--prompts target/prompts.json"
mvn compile exec:java "-Dexec.args=--smoke target/smoke"
python docs/llm/summarize.py target/smoke/llama target/smoke/qwen target/smoke/aya
```

The tests and prompt export run offline once Maven dependencies are cached. Only the smoke command above calls the models. Python 3.9+ with its standard library suffices for aggregation. To recount the archived responses without running any model, use

```sh
python docs/llm/summarize.py docs/llm/smoke/llama docs/llm/smoke/qwen docs/llm/smoke/aya
```

## Controlled prompt comparison

The [fixed LLM design](llm-evaluation.md) covers three models and seven conditions.
It describes offline plan export, conditional scoring and comparisons between models
on the same inputs. The [plan](plan/llm-plan.json) uses the archived model digests.

The [sensitivity analysis](prompt-sensitivity.md) pairs outcomes within the same model.
It includes an offline comparison command, output definitions and a draft methods paragraph.

[The exported prompts](prompts.json) contain the complete system message, every demonstration with its expected output and the user template for each condition. Substitute the surface token for `{{TOKEN}}` once. Native chat templates and inherited model parameters are in each manifest. Use the shared system message and the same ordered examples for all models.

| Condition | A | B | C |
| --- | --- | --- | --- |
| One-shot, affirmative past, 1st person singular | haykırdım | yalvardım | getirdim |
| Bare noun | portakal | mandalina | tencere |
| Plural locative | hastanelerde | pencerelerde | sandalyelerde |
| Singular ablative | elbiseden | çorbadan | şeftaliden |
| First-person singular possessive | kanepem | sürahim | taburem |
| Negative past, 3rd person singular | yutkunmadı | çırpınmadı | homurdanmadı |
| Constructed nonword | qzxv | wqzx | xvqz |

`ZERO` contains no worked example. `ONE_A`, `ONE_B` and `ONE_C` each use the first item of their column. `FEW_A`, `FEW_B` and `FEW_C` each use all seven in that order. The sets were hand selected before testing to vary lexical items while preserving the pattern and order of tags. Compare sets within a shot count to examine example sensitivity. The fixed seed does not test stochastic variability.

The examples retain their complete stems. [The input test](../../src/test/java/Tests/LlamaInputsTest.java) checks both workbook columns after trimming, NFC normalization and Turkish lowercasing. It rejects matching tokens, repeated demonstration roots and any benchmark cell beginning with a selected root or constructed nonword. This conservative check covers the listed roots and regular suffixations. It cannot establish separation for every irregular form or hidden lexical relation. [The demonstration test](../../src/test/java/Wrappers/LlamaTurkish/MorphologyPromptTest.java) checks the examples against Dilbaz for notation consistency. This check covers demonstration notation only. The evaluation uses the existing workbook references and requires no manual annotation.

## Inputs and scoring boundaries

The [benchmark provenance study](benchmark-origin.md) documents inherited inputs and
bare forms, the evidence for reprocessing in 2026 and the limits of comparisons on
lexicon-generated items. Its [case register](archive/origin/cases.tsv) includes
each sheet's first row, even where the historical Llama exports omitted it.

The historical [wrapper](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/blob/a6654ac8cc00683b1a16e6507ba912a721337e1e/src/main/java/Wrappers/LlamaTurkish/LlamaTurkishWrapper.java) included `ahenk` in its JSON illustration, including the nominal zero-shot condition. The historical reader also skipped the first row of each sheet. The old 28,886-case spreadsheets are unchanged. Treat revised prompts, case counts and strict validation as a new protocol.

[Resources/Tests/cases3.xlsx](../../Resources/Tests/cases3.xlsx) is the existing benchmark, Git blob `2878ff38e1e4cc3d57f43d559bf2f3305c783e92`, SHA-256 `078219114218a55cafe091eba7d07c1d2b6dbb40ca1faa0ee884a2089c45dd30`. The workbook has no header rows. The [reader](../../src/main/java/Tests/LlamaParseOnlyRunner.java) uses column A for IS_OA, IS_BILES and IS_CA and column B for the other 11 groups. Both cells blank means no case. Case IDs combine sheet name and one-based physical row number, for example `F_GUDO:1`. The offline test checks 28,900 distinct IDs including all 14 first rows. The smoke input has its own ID and is excluded from benchmark reporting.

The following command is a **full 28,900-request run** for a single condition. It was not run for this check. Change the model alias (`llama`, `qwen`, `aya`), condition and fresh output path together. Preserve the output directory outside the build tree.

```sh
mvn compile exec:java "-Dexec.args=--run qwen ONE_B runs/qwen-one-b"
python docs/llm/summarize.py runs/qwen-one-b
```

The [resumable runner](reviewer-tables.md) records the Git revision, source/input hashes and dirty flag, Java and Ollama versions, model digest, template, default parameters, request, timeout and expected count. Each committed row stores the ID, token, raw Ollama envelope, status, expression, root and any validation error. Repeat the same benchmark command with the same directory to resume. The runner verifies the existing rows before appending. Service failures interrupt the benchmark and leave a separate failure record. The summary script rejects incomplete counts and repeated IDs.

The [adapter](../../src/main/java/Wrappers/LlamaTurkish/LlamaTurkishWrapper.java) uses non-streaming `/api/generate` with JSON mode, temperature 0, top-p 1, seed 42, 2,048 context tokens, 96 generated tokens and no application retries for the paper runner. Model stop parameters are archived where provided. Smoke runs unload after each request. Benchmark runs request 15 minutes of residency.

* `schema_ok` counts a JSON object with exactly one Boolean `parsed` and one string `expression`. No duplicate keys, coercion, prose or fences are accepted.
* `ABSTAINED` means false with an empty string. `INVALID_EXPRESSION` marks an inconsistent flag, a placeholder or rejected notation. Both count toward schema compliance.
* `ANALYSIS` means true with a nonempty root and uppercase alphanumeric tags separated by plus signs, optionally with derivational boundaries. The extracted root uses Turkish lowercasing. The validator does not check the linguistic correctness of lemmas, tags or features.
* All attempted cases stay in the denominator. Invalid JSON, schema failures, truncation and service failures have distinct statuses. The records themselves serve as the rejection log.

The diagnostic summary reports counts by category, overall and with IS_OA excluded for complete benchmark runs. `complete_json` counts completed, syntactically valid JSON responses, including schema rejections. Truncated generations are counted separately. Both JSON and schema percentages use all cases in the group.

See [shared scoring and paper methods](scoring.md) for the criteria applied to every system, including the spreadsheet-based reference check and the offline replay command. Full benchmark runs produce `metrics.tsv` alongside the predictions. The smoke records only support format and connectivity checks. The final paper tables require complete runs of the selected conditions.
