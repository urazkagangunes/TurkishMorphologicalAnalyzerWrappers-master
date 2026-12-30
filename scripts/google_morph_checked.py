"""Emit one ordered [token, analyses] record for each occurrence, including empty lists."""
import json
import multiprocessing as mp
import os
import sys

from turkish_morphology import analyze


def process(word):
    # Let engine errors fail the process. Only a successful query may emit [].
    return word, [str(a) for a in analyze.surface_form(word)]


def main():
    words = [line.rstrip("\r\n") for line in sys.stdin]
    if not words or any(not w or w != w.strip() for w in words):
        raise ValueError("Expected one nonempty trimmed token per line")
    with mp.get_context("fork").Pool(min(8, os.cpu_count() or 1)) as pool:
        for result in pool.imap(process, words, chunksize=200):
            print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
