"""Offline CLI protocol tests. No analyzer installation or network access required."""
import io
import json
from pathlib import Path
import runpy
import sys
from types import SimpleNamespace
import unittest
from unittest.mock import patch

SCRIPT = Path(__file__).resolve().parents[3] / "scripts" / "google_morph_checked.py"


def lookup(word):
    if word == "error":
        raise RuntimeError("engine failed")
    return [] if word == "x" else [word + "[NN]"]


class GoogleOutputTest(unittest.TestCase):
    def invoke(self, data):
        out = io.StringIO()
        fake = SimpleNamespace(analyze=SimpleNamespace(surface_form=lookup))
        with patch.dict(sys.modules, {"turkish_morphology": fake}), \
                patch("multiprocessing.get_context") as context, \
                patch("sys.stdin", io.StringIO(data)), patch("sys.stdout", out):
            pool = context.return_value.Pool.return_value.__enter__.return_value
            pool.imap.side_effect = lambda fn, words, chunksize: map(fn, words)
            runpy.run_path(str(SCRIPT), run_name="__main__")
        return [json.loads(line) for line in out.getvalue().splitlines()]

    def test_occurrences_including_empty(self):
        self.assertEqual(self.invoke("göl\nx\ngöl"),
                         [["göl", ["göl[NN]"]], ["x", []], ["göl", ["göl[NN]"]]])

    def test_errors_propagate(self):
        with self.assertRaises(RuntimeError):
            self.invoke("error")
        with self.assertRaises(ValueError):
            self.invoke("ev\n\n")


if __name__ == "__main__":
    unittest.main()
