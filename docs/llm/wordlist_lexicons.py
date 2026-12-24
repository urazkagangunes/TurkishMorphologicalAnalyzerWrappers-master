"""Read only source lexicons, without building transducers or invoking analyzers."""
from argparse import ArgumentParser
from hashlib import sha256
from pathlib import Path

from archive_errors import normalize
from archive_tables import require, write
from wordlist_projection import rules

TR_FILES = ('adjective adverb clitics conjunction determiner interjection noun '
            'person_names postposition pronoun proper_noun qwords verb verb_la').split()


def extract(tr, google, mortur, out):
    data = []
    keys = {normalize(r['base']) for r in rules()}
    sources = []
    def scan(path, name, group, column=None):
        content = path.read_bytes().replace(b'\r\n', b'\n')
        sources.append([group, name, sha256(content).hexdigest()])
        lines = content.decode('utf-8-sig').splitlines()
        if column:
            require(lines[0].split('\t')[1] == 'root', name)
        for row, line in enumerate(lines, 1):
            if column:
                fields = line.split('\t')
                if row == 1 or len(fields) < 2:
                    continue
                key = fields[1]
            else:
                # Literal source strings only. No restoration of morphophonemic markers.
                fields = line.split('!', 1)[0].split()
                if len(fields) < 2 or fields[0] == 'LEXICON':
                    continue
                key = fields[0]
            if normalize(key) in keys:
                data.append([group, normalize(key), name, row, key])

    for filename in TR_FILES:
        scan(tr / 'lexicon' / filename, filename, 'TRMorph')
    gfiles = sorted((google / 'src/analyzer/lexicon/base').glob('*.tsv'))
    require(gfiles, 'No Google base files')
    for path in gfiles:
        scan(path, path.name, 'GoogleAnalyzer', 'root')
    scan(mortur / 'words.lexc', 'words.lexc', 'MorTur')
    out.mkdir(parents=True, exist_ok=False)
    write(out, 'source-keys.tsv', 'system key file line spelling', data)
    write(out, 'source-files.tsv', 'system file sha256_lf', sources)
    print(len(data), 'literal hits across', len(sources), 'files')


if __name__ == '__main__':
    p = ArgumentParser(description=__doc__)
    for dest in ('trmorph', 'google', 'mortur', 'output'):
        p.add_argument(dest, type=Path)
    args = p.parse_args()
    extract(args.trmorph, args.google, args.mortur, args.output)
