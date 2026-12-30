# -*- coding: utf-8 -*-
"""JSON lines bridge for the original BOUN MP-1.0-Linux64 Python 2 extension."""
from __future__ import print_function
import hashlib
import imp
import json
import locale
import os
import sys

LIBRARY = "539074fd4de20bd5b7e61af9f3c040b4150cd9a3629374297fa215e6504258c4"
FST = "4339e3172905a896f8c1e5ffb869a0313431e4d6733da97c1bf968608bbc2ff3"


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as source:
        for chunk in iter(lambda: source.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def analyze(engine, token):
    if not token or any(c in token for c in u"\x00\r\n"):
        raise ValueError("Invalid SakMP input")
    native = engine.parse(token.encode("utf-8"))
    result = []
    # Preserve the original Python 2 tuple representation, including the weight.
    # Decode the lexical form before projecting the root so all UTF-8 letters survive.
    for item in ([] if native is None else native):
        expr, weight = item
        stem, bracket, tags = expr.decode("utf-8").partition(u"[")
        if not stem or not bracket or not tags.endswith(u"]"):
            raise ValueError("Invalid SakMP analysis")
        result.append([repr(item), stem])
    return [token, result]


def send(record):
    sys.stdout.write(json.dumps(record, ensure_ascii=True, separators=(",", ":")) + "\n")
    sys.stdout.flush()


def main():
    if sys.version_info[:3] != (2, 7, 18):
        raise RuntimeError("MP-1.0-Linux64 needs the dedicated Python 2.7.18 runtime")
    # This exact locale is requested by the native parser. Without it some
    # Turkish words silently lose every candidate, even with a UTF-8 terminal.
    active = locale.setlocale(locale.LC_ALL, "en_US.UTF-8")
    fst = os.path.abspath(sys.argv[1])
    library = os.path.join(os.path.dirname(fst), "TurkishMorphology.so")
    if sha256(fst) != FST or sha256(library) != LIBRARY:
        raise RuntimeError("Unexpected SakMP 1.0 binary or FST")
    engine = imp.load_dynamic("TurkishMorphology", library)
    engine.load_lexicon(fst)
    send({"protocol": "sakmp-1", "python": "2.7.18", "locale": active,
          "python_sha256": sha256(sys.executable), "worker_sha256": sha256(__file__),
          "artifact_sha256": LIBRARY, "resource_sha256": FST})
    for line in iter(sys.stdin.readline, ""):
        words = json.loads(line)
        if not isinstance(words, list):
            raise ValueError("Expected a token array")
        send([analyze(engine, word) for word in words])


if __name__ == "__main__":
    main()
