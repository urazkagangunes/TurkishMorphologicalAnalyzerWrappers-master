# Error analysis and matched examples

## Discussion for the manuscript

These paragraphs describe archived results only. The workbooks preserve a pass flag and the first displayed expression, sometimes with a count of alternatives. For the MorTur benchmark we also recovered the original HFST input and output batches. Examples illustrate observable differences and carry no independent linguistic annotation.

### Table 5. What accounts for the differences in benchmark pass rates?

The [60-input diagnostic](mortur-probe.md) reports a separate follow-up on capitalization and marked stems. The Table 5 analysis distinguishes the archived workbook from the [paired rescoring of the same outputs](mortur-roots.md). Both use the original pass predicates.

MorTur returned at least one candidate for 5,026 of 28,900 cases (17.39%). With the historical wrapper, 1,657 passed the benchmark (5.73% of all inputs) and 3,369 failed the category predicate. We [aligned each archived HFST output block](mortur-audit.md) with its input and both result workbooks. Each of the 23,874 blank cells corresponded to an explicit `+?` response from the lookup program. No input lacked a response, and we found no case where the wrapper discarded a returned analysis and left the cell blank.

All 19,060 proper names began with an uppercase letter and received `+?`, accounting for 79.84% of the blank cells. Outside IS_OA, coverage rose to 5,026/9,840 (51.08%) and historical benchmark pass to 1,657/9,840 (16.84%). For [56 distinct names](archive/mortur/casing.tsv), the corresponding Turkish lowercase spelling also occurred in another category. MorTur returned candidates for 44 of those lowercase forms. For example, *Burcu* received `+?`, whereas *burcu* yielded `burcu<NOM><Num:Sg><Poss:No><Case:Nom>` as its first analysis. These paired records show sensitivity to input case within this overlap. The lowercase reading may be a common word. The comparison cannot establish proper-name recognition or estimate recovery across the full proper-name inventory.

Of MorTur's 3,369 failures with a displayed expression, 3,189 (94.66%) occur in IS_SD. In 2,795 of these 3,189 cases (87.65%), the first displayed expression contains `<STATE>` and the prefix reconstructed with the historical MorTur extraction rule is a strict prefix of the reference form. For example, the reference for *abajurculuğu* is *abajurculuk*. Dilbaz starts its expression with *abajurculuk*, whereas MorTur starts with *abajur* and represents subsequent material through `<Occup><NOM><STATE>`. Zemberek also displays *abajur* followed by derivational tags. The benchmark requires a candidate whose extracted root matches the supplied bare form. A system can therefore expose a shorter base and intermediate derivations yet receive no credit for the item. The association between shorter prefixes and failures does not establish the correctness of the displayed derivations. [Matched expressions and stored decisions](archive/errors/matched-examples.tsv) make this distinction inspectable.

A second pattern concerns symbols inside MorTur stems. For *alkoller*, the first expression begins with `alko{rEÜ}l<NOM>`. The [historical wrapper](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/blob/836dd0cc9df979ff9f1e030012e959d3e1f292c5/src/main/java/Wrappers/MorTur/MorTurSegmenter.java) stops at the opening brace and returns *alko*. Removing the entire braced substring while retaining the final *l* would yield the reference *alkol*. Across 236 failed items with a brace in the first displayed stem, this diagnostic operation recovers the exact reference in only nine cases. For example, removing the marker from `ağ{synIn}z` yields *ağz*, whereas the reference is *ağız*. The [marker audit](archive/errors/mortur-markers.tsv) therefore provides limited evidence of representation sensitivity. We left the archive intact.

We then decoded the stem symbols using the local MorTur rules and rescored all 22,601 saved candidates on the same 28,900 inputs. This changed at least one root on 313 cases. Of those, 224 changed from fail to pass, 17 remained passes and 72 remained failures. The benchmark pass rate increased from 1,657/28,900 (5.73%) to 1,881/28,900 (6.51%). The largest contributions were 117 additional passes in IS_UD and 64 in IS_SD. The [paired results](archive/mortur-roots/comparison.tsv) isolate the effect of the wrapper on reference matching. The lookup results did not change. The 23,874 unknown responses and the remaining 3,145 failures with candidates call for separate explanations.

Dilbaz passed 19,044 of 19,060 proper-name cases (99.92%). Its pooled pass rate of 27,812/28,900 (96.24%) falls to 8,768/9,840 (89.11%) without this category. For *Aada*, Dilbaz displays `aada+NOUN+PROP+A3SG+PNON+NOM` and Zemberek displays `aa+Noun+Abbrv+A3sg+Loc`. Both pass the nonempty-array predicate. In IS_SD, which additionally requires root recovery, Dilbaz passes 5,236/5,970 (87.71%). Among its remaining 734 cases, 656 lack a displayed expression and 78 contain an expression. These comparisons show how both the category weights and the acceptance rule affect the apparent advantage. They leave the contribution of benchmark construction and lexical overlap unresolved.

| Case | Input and reference | First displayed output or relevant prefix | Stored result and interpretation |
| --- | --- | --- | --- |
| IS_UU:8 | *alkoller* → *alkol* | MorTur `alko{rEÜ}l<NOM>` | Originally failed with *alko*. The revised extraction gives *alkol* and passes. |
| IS_SD:1 | *abajurculuğu* → *abajurculuk* | MorTur `abajur<NOM><Occup><NOM><STATE>`, Dilbaz `abajurculuk+NOUN` | MorTur fails and Dilbaz passes. The displayed starting units differ. |
| IS_BI_SI:2 | *acemlaleleri* → *acemlalesi* | Dilbaz `acemlale+NOUN+A3PL+P3PL+NOM` | Pass. The original predicate allows *acemlale*. The first root misses the full reference. |
| F_GUDO:1 | *diyor* → *de* | MorTur `d{E}<VS>`, Dilbaz `de+VERB+POS+PROG1+A3SG` | Dilbaz passes. MorTur initially failed with *d* and passes with *de* after the correction. This category contains only two inputs. |
| F_UD:1 | *ayrılıyor* → *ayır* | Dilbaz `ayrıl+VERB+POS+PROG1+A3SG` | Pass with three candidates recorded. The first displayed prefix alone cannot reconstruct the decision. |
| IS_KG:1 | *ahengi* → *ahenk* | Zemberek `aheng+Noun+A3sg+Acc` | Pass. Zemberek exposes lemma data separately from its formatted expression. The original list of lemmas is unavailable. |

The ITU comparison is limited to the [same 3,870 cases](archive/itu-matched.tsv) for all systems. Its 446 archived failures all have a displayed expression. The historical subset omits both IS_OA and IS_SD and cannot answer how ITU would perform on either group.

### Table 7. How much of the prompt difference occurs on proper names?

Across 28,886 common archived cases, changing from zero-shot to few-shot added expressions for 4,422 inputs and removed them for 270. The net gain was 4,152. Among the 19,059 proper names, 4,085 gained an expression and 260 lost one. The net gain of 3,825 accounts for 92.12% of the total. Among the 9,827 other cases, the corresponding counts were 337 gains and 10 losses. The [paired pattern counts](archive/errors/llama-patterns.tsv) preserve both directions of change.

For *Aanya* (IS_OA:4), only the few-shot condition records an expression, `Aanya+NOUN+PROP+A3SG+PNON+NOM`. For *Aaron* (IS_OA:8), only the zero-shot condition records one. For *Acabay* (IS_OA:210), the one-shot and few-shot expressions both begin with *Acaba*, and only the former contains `PROP`. Each nonempty expression receives coverage credit. These [examples](archive/errors/llama-examples.tsv) illustrate why the additional coverage cannot establish proper-name identification or correct root recovery. The historical workbooks cannot separate invalid responses, explicit abstentions and outages. The current logging protocol records those events separately.

### Table 8. Which word forms separate the analyzers?

The [source audit](wordlist-origin.md) verifies the export and separates the
three additions from the February comparison. The examples below use current
list occurrences. The [historical log table](archive/wordlist/logs.tsv) uses
distinct spellings that have a recorded state path.

The archives support a comparison of recorded outcomes for identical spellings. Dilbaz's first expressions for *bağırıl* and *katıldır* contain `PASS` and `CAUS`, respectively. The former occurs in the Zemberek and GoogleAnalyzer unparsed logs. The latter occurs in the MorTur, TRMorph and SakOffline logs. In the noun–adjective list, Dilbaz displays a derivational boundary before `ADJ+WITH` for *evlerli*, which occurs in the Zemberek, MorTur and SakOffline logs. These examples identify specific divergences involving derived forms. A negative log alone cannot identify the particular rule, dictionary entry or wrapper operation responsible.

| Form | Input occurrences | Archived Dilbaz first expression | Systems whose selected unparsed logs contain the spelling |
| --- | ---: | --- | --- |
| bağırıl | 6 | `bağır+VERB^DB+VERB+PASS+POS+IMP+A2SG` | Zemberek, GoogleAnalyzer |
| katıldır | 6 | `katıl+VERB^DB+VERB+CAUS+POS+IMP+A2SG` | MorTur, TRMorph, SakOffline |
| evlerli | 1 | `ev+NOUN+A3PL+PNON+NOM^DB+ADJ+WITH` | Zemberek, MorTur, SakOffline |
| güzelsi | 1 | `güzel+ADJ^DB+ADJ+JUSTLIKE` | MorTur, SakOffline |
| evki | 1 | No candidate recorded | Dilbaz, Zemberek, TRMorph, MorTur, SakOffline |

The word-list names do not constrain the part of speech of the returned analysis. For instance, *bağırış* in the verb list has an archived Dilbaz output containing `^DB+NOUN+INF3`, and *tümüleri* in the noun–adjective list receives `tümü+PRON+QUANTP+A3PL+P3PL+NOM`. Coverage counts both. A single spelling may also occur more than once. For *bağırıl*, the selected GoogleAnalyzer log has six rows and the Zemberek log has one. The [overlap table](archive/errors/word-list-overlap.tsv) therefore joins exact distinct strings, and the [example table](archive/errors/word-list-examples.tsv) reports both input and log multiplicities. A zero log count establishes only absence from that file.

The Dilbaz verb output contains 516,163 of the 516,166 distinct input strings. The three missing strings are `asdfghjklqwe`, `qwertyuiopzxcv` and `zzzzzzzzzzzz`. We keep these separate from the 16 recorded zero-candidate forms. The noun–adjective output contains records for all 4,500 distinct input strings, including one zero-candidate item. Positive results on these lists alone cannot establish generalization to unseen roots.

## Evidence boundaries

All reference forms come from the existing workbook. We do not assign manual gold labels or infer missing lexical entries, grammaticality or feature errors from a failed predicate. The explicit MorTur responses concern the 14 benchmark batches only. The [other workbook columns](archive/errors/classical.tsv) and word-list logs require their own evidence. The historical MorTur binary was not fingerprinted during the run.

The [audit and reproduction guide](diagnostics.md) gives the commands, data sources, selection rules, output schema and the distinction between historical and current evidence.
