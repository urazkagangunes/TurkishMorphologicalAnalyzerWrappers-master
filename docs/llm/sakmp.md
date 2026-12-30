# SakMP 1.0 and SakOffline

The `sakmp` alias calls the original 64-bit Linux BOUN parser for every input occurrence. The `sak` alias continues to read a saved SakOffline file by exact spelling. Keep the two labels in the results. The [11 missing lookup keys](archive/origin/sak-unavailable.tsv) describe the original file. A live analysis belongs to a new run with its own manifest.

## Fixed compatibility check

At [revision b1caa6f](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/commit/b1caa6fe51b907b30e72e569bd9e002629b158c1), Java sent two batches of five tokens through one worker. All 10 records matched the [stored file](../../Resources/Sak/Cases1-parsed.txt), including the two empty lists and all 23 ordered candidate tuples with their original weights. The [comparison](archive/sakmp-check/comparison.tsv) gives the one-based archive block numbers. The [raw output](archive/sakmp-check/native.txt) and [manifest](archive/sakmp-check/manifest.json) preserve the returned bytes and both digests.

The fixed inputs include two archived empty records, proper names, forms with Turkish letters, verbs and forms with multiple candidates. The check concatenates the selected blocks in test order, with LF line endings and one blank line after each block. It compares the native tuple representations byte for byte. The ten selected cases test compatibility only. They cannot establish agreement on all inputs or linguistic accuracy.

The first local attempt with C.UTF-8 reproduced five blocks. The native library reported a locale error and returned empty lists for the other five tokens, all containing Turkish letters. Generating the requested `en_US.UTF-8` locale in the private runtime restored all five. The worker now checks this locale before loading the model. This observation applies to the local setup. We have no evidence that a locale error affected the historical experiments.

The manifest records the files as checked out on Windows. Git line-ending settings can change the hashes of the entire source tree and reference file. The selected ten blocks are normalized to LF before comparison. Their reference and observed SHA-256 values both equal `41bc28710731d583e863f2ccef0925374042c207c8802cbfe8d4799079e2f06b`.

## Reproduce the check

1. Use the MP-1.0-Linux64 package from SakOriginal.rar in the original MAPaper2019 archive or the matching [archived distribution](https://github.com/ai-ku/tr-en-edu/tree/d0817cdf5e6c23fb420e9c7e2867f7354f58e483/src/hasim-morph/MP-1.0-Linux64). Keep `TurkishMorphology.so`, `turkish.fst` and [the license and attribution](https://github.com/ai-ku/tr-en-edu/blob/d0817cdf5e6c23fb420e9c7e2867f7354f58e483/src/hasim-morph/MP-1.0-Linux64/readme_license.txt) together in `runs/sakmp-local/MP-1.0-Linux64/`. The repository excludes these local files. The worker checks both hashes before loading the extension.

| File | SHA-256 |
| --- | --- |
| TurkishMorphology.so | `539074fd4de20bd5b7e61af9f3c040b4150cd9a3629374297fa215e6504258c4` |
| turkish.fst | `4339e3172905a896f8c1e5ffb869a0313431e4d6733da97c1bf968608bbc2ff3` |

2. Run the [setup script](../../scripts/setup_sakmp_runtime.sh) in Linux from the repository root. The tested Windows configuration uses WSL Ubuntu 24.04 x86-64 and the account `ubuntu_user`. The script needs a C build toolchain, make, curl, tar, xz, localedef with the en_US locale sources, and unshare with user and network namespaces enabled.

```sh
bash scripts/setup_sakmp_runtime.sh
```

The script verifies the CPython 2.7.18 source archive and installs a dedicated interpreter without pip under `~/.local/share/sakmp-1.0/`. Python 2 is obsolete. Use this private interpreter only for the pinned extension. The worker runs with an isolated network namespace, an explicit locale path and no user site packages. It shares filesystem access with the invoking account. Setup leaves the system Python unchanged.

3. Run the following Maven command from the project root with a fresh output directory. On Windows, Java launches the worker in WSL. The same command on Linux uses the current user's home directory.

```sh
mvn compile exec:java "-Dexec.args=--sakmp-check runs/sakmp-check runs/sakmp-local/MP-1.0-Linux64/turkish.fst"
```

A mismatch stops the check with a nonzero return code. The [offline tests](../../src/test/java/SakMPCheckTest.java) include a candidate reorder that retains the same counts. Maven unit tests use fixtures and do not require the Linux extension.

## Journaled experiments

Use the [existing commands](reviewer-tables.md) when a full experiment is authorized. For `--analyzer` and `--surface`, select `sakmp` and pass the FST path as the last argument. For a suite use `sakmp=runs/sakmp-local/MP-1.0-Linux64/turkish.fst`. A batch contains up to 256 inputs. The worker loads the FST once per process. Surface timing includes batch communication and parsing and excludes worker startup. The manifest records the library, FST, worker and interpreter hashes.

The bridge preserves input order, repeated spellings and raw candidate order. It takes the Unicode substring before the first opening bracket as the lexical root, retaining any native stem markers. Empty responses are recorded as `EMPTY`. Communication failures, malformed records and token mismatches stop the uncommitted batch. After a transient interruption the same command resumes with the saved journal. Keep historical records and fresh runs in separate directories.

The package credits Haşim Sak, Tunga Güngör and Murat Saraçlar, *Turkish Language Resources: Morphological Parser, Morphological Disambiguator and Web Corpus* (2008). See also their [description of the stochastic parser](https://aclanthology.org/P09-2069/).
