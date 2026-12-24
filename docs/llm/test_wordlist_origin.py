"""Offline checks for the section 4.3 audit, including a complete table replay."""
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from wordlist_origin import HERE, main, read_keys
from wordlist_projection import bounds, identify, transitions


class WordListTest(unittest.TestCase):
    def test_parallel_zero_and_nonzero_edges(self):
        xml = b"""<statelist>
            <state name="Root"><to name="A"><with>0</with></to></state>
            <state name="A"><to name="B"><with>Hl</with></to></state>
            <state name="B"><to name="C"><with>0</with><with>Hn</with></to></state>
            </statelist>"""
        edges = transitions(xml)
        self.assertEqual((0, 0), bounds(['Root', 'A'], edges))
        self.assertEqual((1, 1), bounds(['Root', 'A', 'B'], edges))
        self.assertEqual((1, 2), bounds(['Root', 'A', 'B', 'C'], edges))
        self.assertEqual((-1, -1), bounds(['Root', 'C'], edges))

    def test_no_silent_prefix_guess(self):
        rules = {'x': [(1, ('ak',)), (2, ('aksa',))], 'y': [(3, ('anla', 'anlıy'))]}
        self.assertRaises(ValueError, identify, 'aksat', 'x', rules)
        self.assertRaises(ValueError, identify, 'bil', 'x', rules)
        self.assertEqual(3, identify('anlıyor', 'y', rules))

    def test_all_published_tables_and_denominators(self):
        with TemporaryDirectory() as tmp:
            out = Path(tmp) / 'audit'
            main(out)
            saved = HERE / 'archive' / 'wordlist'
            self.assertEqual(sorted(p.name for p in saved.glob('*.tsv')), sorted(p.name for p in out.iterdir()))
            for file in out.iterdir():
                self.assertEqual((saved / file.name).read_text(encoding='utf-8'),
                                 file.read_text(encoding='utf-8'), file.name)
            for row in read_keys(out / 'inventory.tsv'):
                name = row['list']
                def total(table, col='rows'):
                    return sum(int(r[col]) for r in read_keys(out / (table + '.tsv')) if r['list'] == name)
                for table in ('bases', 'frequency', 'depth', 'labels'):
                    self.assertEqual(int(row['rows_with_states']), total(table))
                self.assertEqual(int(row['types_with_states']), total('frequency', 'distinct_forms'))
            self.assertEqual([('F_VERB', '686647'), ('F_VERB', '686648'), ('F_VERB', '686649')],
                             [(r['list'], r['input_line']) for r in read_keys(out / 'unlinked.tsv')])


if __name__ == '__main__':
    unittest.main()
