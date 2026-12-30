# Turkish Morphological Analyzers

This repository contains abstractions and operational components for multiple Turkish morphological analyzers to enable comparative analysis. It builds upon the implementation presented in the paper:

> Olcay Taner Yıldız, Begüm Avar, and Gökhan Ercan. 2019. *An Open, Extendible, and Fast Turkish Morphological Analyzer*. In Proceedings of the International Conference on Recent Advances in Natural Language Processing (RANLP 2019), pages 1364–1372, Varna, Bulgaria. INCOMA Ltd.

## Overview

This repository abstracts these components and introduces extensible interfaces to support plugging in additional analyzers for comparative evaluation.

### Prerequisites

- JDK 17 for the tested build (Maven targets Java 10)
- Maven 3.9

### Turkish LLM revision

Open `pom.xml` as a Maven project in IntelliJ IDEA and select a Java 17 project SDK.
Run `mvn test` for the offline checks. The [LLM reproduction guide](docs/llm/README.md)
lists the three local Ollama models, seven prompt conditions, benchmark provenance and
commands to reproduce the one-token connectivity check. No full evaluation runs by default.

The [benchmark provenance study](docs/llm/benchmark-origin.md) traces all 28,900
cases to the archived workbooks, compares the 2019 and 2026 decisions and
reports how dictionary overlap affects the Dilbaz and Zemberek comparison.

The [Section 4.3 source audit](docs/llm/wordlist-origin.md) documents the two
word lists, inferred bases, state paths, repeated spellings and dictionary
matches. It reconstructs the historical denominators and a draft of Table 8.

The [shared scoring guide](docs/llm/scoring.md) defines benchmark pass, coverage and
bare-form recovery for both analyzers and LLMs. It includes the offline replay command,
the archived checks, the table denominators and a draft paragraph for the paper.

See [resuming experiments and generating paper tables](docs/llm/reviewer-tables.md)
for the single-system and suite commands, power-loss recovery, automatic Excel and
TSV exports, archived comparisons and the separate word-list and corpus reports.

The [analyzer output checks](docs/llm/analyzer-evidence.md) explain explicit unknowns,
empty lookups, missing offline records, batch failures and the checked Google launcher.

The [SakMP 1.0 setup and ten-input check](docs/llm/sakmp.md) covers the live
`sakmp` worker and its comparison with the archived `sak` results.

The [prompt sensitivity guide](docs/llm/prompt-sensitivity.md) explains the automatic
A/B/C comparisons, paired changes, proper-name effects and offline export checks.

The [fixed LLM evaluation](docs/llm/llm-evaluation.md) lists the 21 planned conditions,
the denominators for valid responses and bare-form recovery, and the paired comparisons
between models. The [planning workbook](docs/llm/plan/tables.xlsx) contains the request
budget and model identifiers for each condition.

The [error analysis](docs/llm/error-analysis.md) links the discussion of Tables 5, 7
and 8 to the archived evidence. The [diagnostic guide](docs/llm/diagnostics.md)
explains how to rebuild the seven tables, inspect individual predictions and compare
completed word-list runs without calling a model or analyzer.

The [MorTur rescoring guide](docs/llm/mortur-roots.md) compares the historical
and corrected root extraction on 28,900 fixed inputs. The [comparison workbook](docs/llm/archive/mortur-roots/tables.xlsx)
and all ordered candidate expressions are available for offline verification.
