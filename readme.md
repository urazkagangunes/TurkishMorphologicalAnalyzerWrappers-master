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

The [shared scoring guide](docs/llm/scoring.md) defines benchmark pass, coverage and
bare-form recovery for both analyzers and LLMs. It includes the offline replay command,
the archived checks, the table denominators and a draft paragraph for the paper.

See [resuming experiments and generating paper tables](docs/llm/reviewer-tables.md)
for the single-system and suite commands, power-loss recovery, automatic Excel and
TSV exports, archived comparisons and the separate word-list and corpus reports.

The [prompt sensitivity guide](docs/llm/prompt-sensitivity.md) explains the automatic
A/B/C comparisons, paired changes, proper-name effects and offline export checks.
