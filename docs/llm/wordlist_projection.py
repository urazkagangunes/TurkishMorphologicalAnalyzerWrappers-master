"""Optional read-only verification of the local Table 8 source workbook."""
import argparse
from collections import defaultdict
import csv
import gzip
from hashlib import sha256
from itertools import zip_longest
from pathlib import Path
from xml.etree import ElementTree
from zipfile import ZipFile

from archive_tables import require

HERE = Path(__file__).parent
WORKBOOK = '9a3a58534620d8341b495ae488aa511d0627eed11c1c1edfd9b677f8856d1d8f'
FSM = 'b96a011c456ff74bf6e0ba28c9a83e48b743ba5832bf471031ac4200b00539ea'
SHEETS = {'F_VERB': ('Fiil', 12, 686649), 'IS_NOUN_ADJ': ('İsim-Sıfat', 7, 7376)}
EXTRAS = ('asdfghjklqwe', 'qwertyuiopzxcv', 'zzzzzzzzzzzz')


def rules():
    with (HERE / 'wordlist-bases.tsv').open(encoding='utf-8', newline='') as f:
        return list(csv.DictReader(f, delimiter='\t'))


def transitions(xml):
    edges = defaultdict(set)
    for state in ElementTree.fromstring(xml):
        for dest in state.findall('to'):
            pair = state.attrib['name'], dest.attrib['name']
            for arc in dest.findall('with'):
                require(arc.text and arc.text.strip(), pair)
                edges[pair].add(arc.text.strip() != '0')
    return edges


def bounds(path, edges):
    """Bounds count nonzero transition labels. Parallel edges can disagree."""
    lo = hi = 0
    for pair in zip(path, path[1:]):
        choices = edges.get(pair)
        if not choices:
            return -1, -1
        lo += min(choices)
        hi += max(choices)
    return lo, hi


def identify(word, state, mapping):
    hits = [i for i, prefixes in mapping[state] if word.startswith(prefixes)]
    require(len(hits) == 1, ('Missing or ambiguous inferred base', word, state))
    return hits[0]


def project(sheet, name, edges, out):
    title, width, n = SHEETS[name]
    mapping = defaultdict(list)
    for index, r in enumerate(rules(), 1):
        if r['list'] == name:
            mapping[r['start']].append((index, tuple(r['prefixes'].split('|'))))
    rows = iter(sheet.values)
    require(next(rows) == ('Kelime', *(f'State{i}' for i in range(1, width + 1))), title)
    paths = {}
    digest = sha256()
    seen = 0
    with (Path('Datas') / name).open(encoding='utf-8') as source:
        for i, (record, line) in enumerate(zip_longest(rows, source), 1):
            require(record and line and isinstance(record[0], str), (title, i + 1))
            word = record[0].strip()
            require(word and word == line.rstrip('\r\n'), ('Input mismatch', title, i + 1))
            path = tuple(x for x in record[1:] if x is not None)
            require(record[1:1+len(path)] == path and all(isinstance(v, str) and v for v in path),
                    ('Noncontiguous state path', title, i + 1))
            if path:
                group = identify(word, path[0], mapping)
                if path not in paths:
                    paths[path] = (i, len(path) - 1, *bounds(path, edges))
                data = group, *paths[path]
            else:
                require(name == 'F_VERB' and i > n - len(EXTRAS) and word == EXTRAS[i-n-1], (title, i))
                data = (0, 0, -1, -1, -1)
            encoded = ('\t'.join(map(str, data)) + '\n').encode('ascii')
            out.write(encoded)
            digest.update(encoded)
            seen += 1
    require(seen == n, title)
    print(name, seen, 'rows,', len(paths), 'state paths, SHA-256 of numeric rows', digest.hexdigest())


def main(workbook, jar, out):
    import openpyxl
    require(sha256(workbook.read_bytes()).hexdigest() == WORKBOOK, 'Different source workbook')
    with ZipFile(jar) as z:
        raw = z.read('turkish_finite_state_machine.xml')
    require(sha256(raw).hexdigest() == FSM, 'Different comparison FSM')
    edges = transitions(raw)
    book = openpyxl.load_workbook(workbook, read_only=True, data_only=False)
    try:
        out.mkdir(parents=True, exist_ok=False)
        for name, (title, _, _) in SHEETS.items():
            with (out / (name + '.tsv.gz')).open('xb') as f:
                with gzip.GzipFile(filename='', mode='wb', fileobj=f, mtime=0) as stream:
                    project(book[title], name, edges, stream)
    finally:
        book.close()


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('workbook', type=Path)
    p.add_argument('output', type=Path)
    jar = ('io/github/starlangsoftware/MorphologicalAnalysis/1.0.69/MorphologicalAnalysis-1.0.69.jar')
    p.add_argument('--jar', type=Path, default=Path.home()/'.m2'/'repository'/jar)
    a = p.parse_args()
    main(a.workbook, a.jar, a.output)
