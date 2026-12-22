# Sensitivity to demonstration selection

The [comparison code](../../src/main/java/PromptSensitivity.java) reuses the validated benchmark records. It adds no model requests and changes no prompts, inputs, reference forms or benchmark predicates. The historical spreadsheets contain one set per shot count. They cannot supply the three matched sets required here.

## Methods paragraph for the manuscript

We examine sensitivity to demonstration selection separately for each model and shot count. We vary the lexical items across three preselected sets (A, B and C) while holding the example count and order of morphological patterns fixed. Each one-shot prompt contains the first example of its corresponding seven-example prompt. We report the three observed percentages, their mean, population standard deviation and range in percentage points. We also count cases whose binary outcome differs across sets. We compare each condition with the example-free baseline on identical inputs, reporting the numbers of newly passed and newly failed cases. We repeat this comparison within each category, for proper names alone and after excluding proper names. We evaluate JSON completion, schema compliance and explicit abstention separately from analysis coverage, the category-specific benchmark pass rate and bare-form recovery. The fixed-seed design describes variation across the selected demonstrations. It does not estimate run-to-run variability or establish that a prompting strategy is generally more reliable.

## Comparisons

For each model, select the seven conditions in the [prompt guide](README.md#controlled-prompt-comparison). The [suite command](reviewer-tables.md#run-and-resume-when-an-experiment-has-been-authorized) writes the comparison automatically to `comparison/tables.xlsx` and one TSV per sheet. The same tables can be generated offline after the directories already exist. This example uses one model with all seven conditions. Use a fresh output directory.

```sh
mvn compile exec:java "-Dexec.args=--tables runs/llama-report runs/study/llama-ZERO runs/study/llama-ONE_A runs/study/llama-ONE_B runs/study/llama-ONE_C runs/study/llama-FEW_A runs/study/llama-FEW_B runs/study/llama-FEW_C"
```

The directories may appear in any order. Each prediction log must match the canonical workbook order. The reader checks each case ID and token, revalidates the raw response and rejects duplicate systems, incomplete logs or incompatible settings. Within a model, the input hash, recorded model digest, runtime version, chat template, parameters, system prompt and model details must agree. If legacy metadata lacks a digest in every condition, `PromptSets` marks it as unrecorded. Check the `Versions` sheet before attributing a contrast to a particular checkpoint. Analyzer results remain in the shared comparison sheets.

| Contrast | Pairs per complete model | Interpretation |
| --- | ---: | --- |
| ZERO to each one-shot or few-shot condition | 6 | Change relative to the example-free prompt |
| A to B, A to C, B to C at fixed shot count | 6 | Differences associated with lexical substitutions in the selected sets |
| ONE_A to FEW_A, ONE_B to FEW_B, ONE_C to FEW_C | 3 | Effect observed when adding six specific demonstrations to the same first example |

A matched one-to-seven comparison changes both the example count and the content supplied by the six additions. It cannot isolate a pure causal effect of shot count.

## Output guide

| Sheet | Lowercase TSV | What to inspect |
| --- | --- | --- |
| PromptSets | `promptsets.tsv` | Available baseline, missing A/B/C conditions, triplet completeness and digest availability |
| Sensitivity | `sensitivity.tsv` | Rates and success counts by set, mean, SD, minimum, maximum, range and counts of cases that change outcome |
| PromptMacro | `promptmacro.tsv` | The same rate summaries after weighting each eligible category equally, with and without IS_OA |
| PairedChanges | `pairedchanges.tsv` | Both yes, both no, gains, losses, net changes and percentage-point differences |
| NameEffect | `nameeffect.tsv` | Contribution of IS_OA to coverage and benchmark changes, including a direction-reversal indicator |
| PromptCases | `promptcases.tsv` | One row per model and case ID, the recorded status and extracted root for each condition, three outcome flags and the A/B/C patterns |
| Format | `format.tsv` | Counts by response status, completed JSON, schema compliance, analysis and abstention rates |

A partial triplet is listed in `PromptSets`. Only complete triplets contribute to `Sensitivity` and `PromptMacro`. A missing baseline leaves the ZERO columns at `NA`. Only available, prespecified pairs contribute to paired tables. Tables with no eligible comparisons are omitted. For three complete models, the case sheet contains 86,700 data rows, one per physical workbook case per model. Raw expressions remain in each condition's prediction log under the same ID.

### Denominators and units

* `COVERAGE` and `BENCHMARK` use every case in the scope. `BARE_FORM` compares the single candidate to the normalized workbook reference using the [shared scoring rules](scoring.md). The full reference denominator is 8,239 across 11 categories. No reference is inferred for IS_OA, IS_BILES or IS_CA.
* `COMPLETE_JSON` includes a completed response with valid JSON even when its schema fails. `SCHEMA_OK` requires the two fields and types specified in the prompt. `ABSTAINED` requires a false flag with an empty expression. Invalid and truncated generations stay in the unconditional denominators. Operational failures interrupt the run.
* `ALL` pools 28,900 cases. `IS_OA` contains 19,060 proper names. `WITHOUT_IS_OA` pools the other 9,840 cases. Category rows retain their own denominators. For macro rates, take the arithmetic mean of unrounded eligible category rates within each set, then summarize those three means. Small groups such as F_GUDO have the same macro weight as large groups.
* For three percentages A, B and C, the mean is `m = (A+B+C)/3`. The descriptive SD is `sqrt(((A-m)^2 + (B-m)^2 + (C-m)^2)/3)`. The range is the largest minus the smallest percentage. ZERO is separate from all three calculations. Round only for display, to four decimals.
* The `changed` count includes every case with both a yes and a no among A/B/C. The per-case patterns are `ALL_PASS`, `ALL_FAIL` or `MIXED` for each primary measure. Different expressions can have the same binary outcome. An equal aggregate rate can also hide different successful cases.
* In a directed comparison, `gained` means no to yes and `lost` means yes to no. The net count is gained minus lost. The difference in percentage points is `100 × net / eligible`. For abstentions a gain means more abstentions. A zero denominator gives `NA`.
* In `NameEffect`, `all_net = oa_net + other_net`. The signed share is `100 × oa_net / all_net`. It can exceed 100% or be negative when effects offset, and is undefined when the net change is zero. A reversal requires opposite nonzero signs in the full and non-name comparisons.

## Validation

```sh
mvn test
mvn "-Dtest=PromptScaleCheck" test
```

[PromptSensitivityTest](../../src/test/java/PromptSensitivityTest.java) uses synthetic responses to check identical rates with different successful cases, direction reversals, schema and JSON errors, abstentions, independent model grouping, incomplete sets, incompatible digests and Excel/TSV agreement. [PromptScaleCheck](../../src/test/java/PromptScaleCheck.java) exercises the full 21-condition export using two synthetic response patterns across the actual IDs. These checks make no model requests and publish no experimental scores.
