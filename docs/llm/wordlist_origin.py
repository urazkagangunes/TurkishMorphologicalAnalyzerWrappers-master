"""Reconstruct Section 4.3 evidence with the standard library. Never call an analyzer."""
import argparse
from collections import Counter, defaultdict
import csv
import gzip
from hashlib import sha256
from itertools import zip_longest
from pathlib import Path

from archive_errors import LISTS, LOGS, normalize
from archive_tables import require, write
from wordlist_projection import EXTRAS, HERE, SHEETS, rules

SOURCE = HERE / 'archive' / 'wordlist-source'
DIGESTS = {
    'F_VERB': '923a15fd54483b86bfc2a8933eb83ad4cb073541075b899da673e86e780d726c',
    'IS_NOUN_ADJ': '05cb1d164b092bb35247374b338bd92fea219366f331f71cfa307b6b15b83069',
    'F_VERB.tsv.gz': '22fbbc48ba7bbcb220fce995d9b1b18c3ce516eb78ca010c470e4758f8a8086f',
    'IS_NOUN_ADJ.tsv.gz': 'a49efdd624c34fd428fb35bacadb1074ec43036202fc412f8f020cfb62c5e81f',
    'DilbazWrapper_F_VERB.txt': '2d368f1b3a31f684769b8004f5c7ca40755e1d85add92ecb1ebd47fc99fd4369',
    'DilbazWrapper_IS_NOUN_ADJ.txt': '36624566a6ff7befd9565aa4d0d2e6a5cb490cdb282c0a17427c0c333a217dbc',
    'wordlist-bases.tsv': 'a82478b268b6c8a9d9f22a9be13dde9b92c578ebe7d7c746302deb4890f582f1',
    'java-keys.tsv': 'cf39cf3d9f71202a850665f80b1266e0c1e05107b005c4e98cefa1f42c3918d8',
    'source-files.tsv': '4323bce68ebade0d970beb24c38a1a4248c9c9213a297d19fa482ae11f6a4dc0',
    'source-keys.tsv': 'dc55b4b9cfddbbda60f20e139cdb6ca20a44996a1805db7ea36c215cfa2c5988',
}


def digest(path):
    """Hash uncompressed metadata and normalize LF on Git text checkouts."""
    data = gzip.decompress(path.read_bytes()) if path.suffix == '.gz' else path.read_bytes()
    value = sha256(data.replace(b'\r\n', b'\n')).hexdigest()
    require(value == DIGESTS.get(path.name, value), f'Unexpected source revision: {path}')
    return value


def read_keys(path):
    with path.open(encoding='utf-8', newline='') as f:
        return list(csv.DictReader(f, delimiter='\t'))


def identities(name, words, path_file, ruleset):
    """Tie each numeric row to a spelling, an initial state and its first equivalent path."""
    paths = {}
    with gzip.open(path_file, 'rt', encoding='ascii') as f:
        for line_no, (word, row) in enumerate(zip_longest(words, f), 1):
            require(word and row, ('Row count mismatch', name, line_no))
            group, first, depth, low, high = map(int, row.split())
            if not group:
                require((first, depth, low, high) == (0, -1, -1, -1) and word in EXTRAS, line_no)
            else:
                r = ruleset[group-1]
                require(r['list'] == name and word.startswith(tuple(r['prefixes'].split('|'))), line_no)
                require(1 <= depth < SHEETS[name][1] and ((low, high) == (-1, -1) or 0 <= low <= high <= depth),
                        ('Invalid depth', line_no))
                item = r['start'], depth, low, high
                if first == line_no:
                    paths[first] = item
                require(paths.get(first) == item, ('Path index', first, line_no))
            yield line_no, word, group, first, depth, low, high


def lexical(ruleset, per_base, tables):
    java = read_keys(SOURCE / 'java-keys.tsv')
    require([r['base'] for r in java] == [r['base'] for r in ruleset], 'Different key order')
    external = defaultdict(set)
    for r in read_keys(SOURCE / 'source-keys.tsv'):
        external[r['system']].add(r['key'])
    require(set(external) == {'MorTur', 'GoogleAnalyzer', 'TRMorph'}, 'Missing source keys')
    for name in SHEETS:
        count = Counter()
        n = 0
        for i, (r, j) in enumerate(zip(ruleset, java), 1):
            if r['list'] != name:
                continue
            c = per_base[i]
            n += 1
            flags = [int(j['Dilbaz']), int(j['Zemberek'])]
            flags += [int(normalize(r['base']) in external[s]) for s in ('TRMorph', 'GoogleAnalyzer', 'MorTur')]
            count.update(dict(enumerate(flags)))
            tables['bases'].append([name, r['start'], r['base'], c['first'], c['example'], c['rows'],
                                    *flags, j['verb_class']])
        for i, system in enumerate(('Dilbaz', 'Zemberek', 'TRMorph', 'GoogleAnalyzer', 'MorTur', 'SakOffline', 'ITUWeb')):
            found = count[i] if i < 5 else 'NA'
            tables['lexicons'].append([name, system, n, found, f'{100*found/n:.4f}' if i < 5 else 'NA'])


def logged(path):
    with path.open(encoding='utf-8-sig') as f:
        for line in f:
            if line.strip() and line.strip() != 'Wrapper\tWord':
                yield line.strip().split('\t')[-1]


def audit_logs(name, counts, extra, tables):
    archive = Path('Outputs', 'DilbazWrapper_' + name + '.txt')
    tables['sources'].append([archive.as_posix(), digest(archive)])
    zeros = set()
    with archive.open(encoding='utf-8-sig') as f:
        for word, line in zip_longest(counts, f):
            require(line and word, ('Incomplete Dilbaz records', word))
            stored, n, expr = line.rstrip('\r\n').split('\t')
            require(stored == word and (int(n) > 0) == bool(expr), ('Stored order or count', word))
            if not expr:
                zeros.add(word)
    for system, fmt in LOGS.items():
        path = Path('Results', fmt.format(LISTS[name][0]))
        tables['sources'].append([path.as_posix(), digest(path)])
        misses = Counter(logged(path))
        require(not (misses.keys() - counts.keys()), ('Unexpected log tokens', path))
        if system == 'Dilbaz':
            require(misses.keys() == zeros, 'Dilbaz misses differ from full output')
        n = len(counts)
        tables['logs'].append([name, system, n, len(misses), f'{100*len(misses)/n:.4f}',
                               sum(misses.values()), sum(misses[t] for t in extra), path.as_posix()])
    return zeros


def summarize(name, ruleset, per_base, tables, source):
    path = Path('Datas', name)
    metadata = source / (name + '.tsv.gz')
    for file in (path, metadata):
        tables['sources'].append([file.name if file == metadata else file.as_posix(), digest(file)])
    words = path.read_text(encoding='utf-8').splitlines()
    require(len(words) == SHEETS[name][2] and all(w and w == w.strip() for w in words), name)
    extra = EXTRAS if name == 'F_VERB' else ()
    core = len(words) - len(extra)
    require(tuple(words[core:]) == extra, name)
    counts = Counter(words[:core])
    require(counts.keys().isdisjoint(extra), name)
    zeros = audit_logs(name, counts, extra, tables)
    depth_rows, depth_empty, intervals, freq = Counter(), Counter(), Counter(), Counter(counts.values())
    depth_types, path_ids, seen = defaultdict(set), set(), set()
    for i, token, group, first, depth, lo, hi in identities(name, words, metadata, ruleset):
        if i > core:
            require(not group, i)
            tables['unlinked'].append([name, i, i+1, token, 'no_states', 'no_record'])
            continue
        require(group, i)
        state = per_base[group]
        if not state:
            state.update(first=i, example=token, rows=0)
        state['rows'] += 1
        depth_rows[depth] += 1
        depth_empty[depth] += token in zeros
        depth_types[depth].add(token)
        intervals[lo, hi] += 1
        path_ids.add(first)
        seen.add((token, first))
    require(sum(depth_rows.values()) == core and sum(k*v for k, v in freq.items()) == core, name)
    tables['inventory'].append([name, len(words)+1, len(words), len(set(words)), core, len(counts),
                                core-len(counts), len(counts)-freq[1], len(path_ids), len(seen),
                                len({r['start'] for r in ruleset if r['list'] == name}),
                                len({r['base'] for r in ruleset if r['list'] == name}), len(zeros), sum(depth_empty.values())])
    for d, n in sorted(depth_rows.items()):
        tables['depth'].append([name, d, n, f'{100*n/core:.4f}', len(depth_types[d]), depth_empty[d]])
    for (lo, hi), n in sorted(intervals.items()):
        tables['labels'].append([name, lo if lo >= 0 else 'NA', hi if hi >= 0 else 'NA', n, f'{100*n/core:.4f}'])
    for times, types in sorted(freq.items()):
        tables['frequency'].append([name, times, types, times*types])

HEADERS = {
    'inventory': 'list sheet_rows_incl_header list_rows list_types rows_with_states types_with_states repeat_rows '
                 'repeated_types distinct_paths distinct_form_path_pairs start_states inferred_bases dilbaz_empty_types '
                 'rows_with_empty_type',
    'depth': 'list transitions rows pct_of_rows distinct_forms_at_depth rows_with_empty_dilbaz_type',
    'labels': 'list min_nonzero_labels max_nonzero_labels rows pct_of_rows',
    'frequency': 'list occurrences_per_type distinct_forms rows',
    'bases': 'list start inferred_base first_line example rows Dilbaz Zemberek TRMorph GoogleAnalyzer MorTur Dilbaz_class',
    'lexicons': 'list system inferred_bases matched_keys matched_pct',
    'logs': 'list system types_with_states logged_types pct_of_types logged_rows unlinked_log_rows file',
    'unlinked': 'list input_line sheet_row token state_status dilbaz_status',
    'sources': 'file sha256_lf_uncompressed',
}


def main(out, source=SOURCE):
    tables = defaultdict(list)
    for f in (HERE / 'wordlist-bases.tsv', SOURCE / 'java-keys.tsv', SOURCE / 'source-files.tsv',
              SOURCE / 'source-keys.tsv'):
        tables['sources'].append([f.name, digest(f)])
    ruleset, per_base = rules(), defaultdict(dict)
    for name in SHEETS:
        summarize(name, ruleset, per_base, tables, source)
    require(len(per_base) == len(ruleset), 'Unused base mapping')
    lexical(ruleset, per_base, tables)
    out.mkdir(parents=True, exist_ok=False)
    for key, header in HEADERS.items():
        write(out, key + '.tsv', header, tables[key])
    print('Checked both lists and published projections, wrote', len(HEADERS), 'tables')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path)
    parser.add_argument('--projection', type=Path, default=SOURCE)
    opts = parser.parse_args()
    main(opts.output, opts.projection)
