# Fixed LLM design and matched evaluation

The [workbook](plan/tables.xlsx), [TSV](plan/llmplan.tsv) and [machine-readable plan](plan/llm-plan.json) describe a prospective experiment. They contain no benchmark predictions. Keep the [historical 28,886-row comparison](reviewer-tables.md#interpretation-of-the-archived-comparison) separate.

## Design

Each model receives the same [28,900 workbook cases](../../Resources/Tests/cases3.xlsx) in physical row order under seven [prompt conditions](prompts.json). All 14 first rows count. The request budget is 3 × 7 × 28,900 = **606,900 initial requests**. A restart can repeat an unfinished request.

| Order | Model tag and archived manifest | Conditions in execution order | Inputs across conditions |
| --- | --- | --- | ---: |
| 1–7 | [llama3.1:8b](smoke/llama/manifest.json) | ZERO, ONE_A, ONE_B, ONE_C, FEW_A, FEW_B, FEW_C | 202,300 |
| 8–14 | [qwen3:4b-instruct](smoke/qwen/manifest.json) | ZERO, ONE_A, ONE_B, ONE_C, FEW_A, FEW_B, FEW_C | 202,300 |
| 15–21 | [aya-expanse:8b](smoke/aya/manifest.json) | ZERO, ONE_A, ONE_B, ONE_C, FEW_A, FEW_B, FEW_C | 202,300 |

The example counts are 0, 1 and 7. Sets A, B and C vary the examples within each nonzero count. See [selection and overlap checks](README.md#controlled-prompt-comparison). Temperature is 0, top-p is 1, seed is 42, context length is 2,048 and generation is limited to 96 tokens. The fixed seed gives one observation per model, prompt and case. The [within-model analysis](prompt-sensitivity.md) describes sensitivity to these particular sets.

The plan records the workbook SHA-256, model digests from the three archived installations and a SHA-256 for each request template. The latter hashes the UTF-8 compact JSON built by the wrapper with `{{TOKEN}}` as the input. It includes the model tag, prompt text, output format and decoding settings. Offline export uses local files only. For each live condition the runner checks the installed digest and request against the plan before inference. The run manifest records the actual runtime, native chat template and model details. Preserve it alongside the predictions and record the Git commit in the paper.

## Offline commands

From the repository root with JDK 17 and Maven 3.9, use a new output folder for each export. The following commands do not contact Ollama. The first tests the fixed design and simulated responses. The second recreates the three planning files.

```sh
mvn test "-Dtest=LlmPlanTest,LlmEvaluationTest"
mvn compile exec:java "-Dexec.args=--llm-plan target/llm-plan"
```

After the 21 logs exist, rebuild the comparison from their manifests and raw predictions.

```sh
mvn compile exec:java "-Dexec.args=--llm-tables runs/llm-fixed runs/llm-replay"
```

The reader requires all 21 directories, from `llama-ZERO` through `aya-FEW_C`. It checks the published plan, run settings, physical IDs and tokens, decodes each saved response again and rejects incomplete logs. It never fills a gap by calling a model. For a subset of completed conditions use [the general offline comparison](reviewer-tables.md#report-files-and-offline-comparison). Its tables describe only the supplied systems.

## Reading the results

The Excel sheets have matching lowercase TSV files. Each LLM condition has 16 scopes covering the complete benchmark (`ALL`), the 9,840 inputs outside the proper-name group (`WITHOUT_IS_OA`) and each of the 14 categories, including the 19,060 proper names (`IS_OA`). Each physical row contributes once even if two surface spellings coincide. Percentages use the counts before rounding. A zero denominator gives `NA`.

| Sheet | What counts | Denominator |
| --- | --- | --- |
| Format | Completed JSON, accepted schema and individual response statuses | All inputs in scope for JSON and schema rates. The conditional analysis rate uses schema-compliant responses. |
| LlmOutputs | Valid responses, invalid responses, accepted analyses and explicit abstentions | All inputs in scope. The final column gives accepted analyses divided by valid responses. |
| LlmBenchmark | Passes under the shared [category predicates](scoring.md) | All inputs for the primary score, then valid responses and accepted analyses separately |
| LlmRoots | First-candidate normalized bare form matching column A | Cases with a paired reference, then valid responses and accepted analyses among those cases |
| ModelPairs | Success or failure on each matched row, by prompt and measure | The shared eligible set defined below |

**Valid responses** comprise `ANALYSIS` and `ABSTAINED`. An explicit abstention has `parsed=false` and an empty expression. An analysis must pass the notation validator. An invalid expression in a schema-compliant response increases `schema_ok` and `invalid_output`. A malformed JSON value, a rejected schema, a rejected expression, a truncated response and an abstention each contribute a failure to the primary benchmark rate. The runner records API and transport failures separately and stops. Resuming retries the unfinished case. There are no automatic generation retries.

For example, [one synthetic test](../../src/test/java/LlmEvaluationTest.java) has eight inputs, six complete JSON values, five accepted schemas, four valid responses, three analyses and two passes. Its primary rate is 2/8 (25%). Including the abstention in the valid-response denominator gives 2/4 (50%). Conditioning on analysis gives 2/3 (66.67%). The latter two rates depend on which cases the model can answer. Always report the primary rate and the denominator alongside them.

Bare-form recovery uses trimming, Unicode NFC and Turkish lowercasing. Only 11 groups have paired references. `IS_OA`, `IS_CA` and `IS_BILES` contribute to the original benchmark through candidate availability and have no bare-form score. The special benchmark rule for `IS_BI_SI` accepts a shortened alternative. The additional normalized comparison requires the complete reference. These measures cannot establish POS, feature or full-analysis correctness. Use `Averages` for shared micro and macro results and `ProperNames` for the effect of including proper names.

## Paired model comparisons

`ModelPairs` appears when two models share a condition. Model tags determine left and right in ascending order. The comparison checks identical case IDs, tokens, references and workbook hash. Each eligible row contributes to exactly one of `both_yes`, `left_only`, `right_only` or `neither`. The reported change in percentage points is 100 × (right_only − left_only) / eligible. The two percentages always use the same denominator.

| Measure | Eligible inputs in the scope |
| --- | --- |
| COMPLETE_JSON, SCHEMA_OK, VALID_OUTPUT, ANALYSIS, BENCHMARK | All |
| BARE_FORM | Inputs with a reference |
| BENCHMARK_BOTH_VALID | Both models returned a valid response |
| BENCHMARK_BOTH_ANALYZED | Both models returned an accepted analysis |
| BARE_FORM_BOTH_ANALYZED | Both models returned an accepted analysis and the case has a reference |

For the full design this yields 3 model pairs × 7 prompts × 16 scopes × 9 measures = 3,024 rows. Use the common conditional rows to compare the same cases. Subtracting two per-model conditional rates can compare different inputs. These are descriptive differences on the fixed cases.

## Live execution only after authorization

**This command starts or resumes the full experiment.** The offline commands above suffice for design checks.

```sh
mvn compile exec:java "-Dexec.args=--llm-suite runs/llm-fixed"
```

The suite saves its order and hashes in `runs/llm-fixed/plan.json`. After a shutdown, repeat the same command in the same checkout and folder. The [journal](reviewer-tables.md#checkpoint-rules) validates committed records and resumes at the first unfinished case. Completed conditions are replayed locally. Once all conditions are complete the suite writes `runs/llm-fixed/comparison/tables.xlsx` and the TSV files. All reporting uses the recorded responses and adds no inference requests.
