import Tests.BenchmarkScore;
import Tests.LlamaParseOnlyRunner.Input;
import zemberek.morphology.lexicon.DictionaryItem;
import zemberek.morphology.lexicon.RootLexicon;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.*;

/** Literal membership in pinned resources. Never constructs an analyzer or generates test items. */
final class BenchmarkLexicons {
    private static final String D = "turkish_dictionary.txt";
    private static final String Z = "tr/lexicon.bin";

    private static byte[] checked(String name, String expected) throws Exception {
        try (InputStream stream = BenchmarkLexicons.class.getClassLoader().getResourceAsStream(name)) {
            if (stream == null) throw new IOException("Missing dictionary " + name);
            byte[] bytes = stream.readAllBytes();
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) hex.append(String.format("%02x", b));
            if (!expected.contentEquals(hex)) throw new IOException("Unexpected dictionary revision " + name);
            return bytes;
        }
    }

    private static Map<String, Set<String>> dilbazDictionary() throws Exception {
        byte[] words = checked(D, "8953bca0893b8970f6f6d543177bb7ed604352a5c8f45dfef7c265e01719e84a");
        Map<String, Set<String>> dilbaz = new HashMap<>();
        for (String line : new String(words, StandardCharsets.UTF_8).split("\\R")) {
            String[] fields = line.trim().split("\\s+");
            if (!fields[0].isEmpty()) {
                dilbaz.computeIfAbsent(BenchmarkScore.normalize(fields[0]), k -> new HashSet<>())
                        .addAll(Arrays.asList(fields).subList(1, fields.length));
            }
        }
        return dilbaz;
    }

    private static Set<String> zemberekDictionary() throws Exception {
        checked(Z, "33dd79134112f5ee3153b4bddb64c22e229444448835d486a94fa189985d0ef1");
        Set<String> zemberek = new HashSet<>();
        for (DictionaryItem item : RootLexicon.getDefault()) {
            zemberek.add(BenchmarkScore.normalize(item.normalizedLemma()));
        }
        if (zemberek.isEmpty()) throw new IOException("Empty Zemberek inventory");
        return zemberek;
    }

    static void wordListSnapshot(Path out) throws Exception {
        Map<String, Set<String>> dilbaz = dilbazDictionary();
        Set<String> zemberek = zemberekDictionary();
        List<String> rules = Files.readAllLines(Paths.get("docs/llm/wordlist-bases.tsv"));
        if (!rules.get(0).equals("list\tstart\tbase\tprefixes")) throw new IOException("Unexpected rule columns");
        StringBuilder rows = new StringBuilder("base\tDilbaz\tZemberek\tverb_class\n");
        for (String rule : rules.subList(1, rules.size())) {
            String[] fields = rule.split("\t", -1);
            String key = BenchmarkScore.normalize(fields[2]);
            String match = "NA";
            if (fields[1].startsWith("VerbalRoot(") && fields[1].endsWith(")")) {
                String flag = fields[1].substring("VerbalRoot(".length(), fields[1].length() - 1);
                match = dilbaz.getOrDefault(key, Set.of()).contains(flag) ? "1" : "0";
            }
            rows.append(fields[2]).append('\t').append(dilbaz.containsKey(key) ? 1 : 0)
                    .append('\t').append(zemberek.contains(key) ? 1 : 0).append('\t').append(match).append('\n');
        }
        RunJournal.writeOnce(out.resolve("java-keys.tsv"), rows.toString());
    }

    static void snapshot(List<Input> inputs, Path out) throws Exception {
        Map<String, Set<String>> dilbaz = dilbazDictionary();
        Set<String> zemberek = zemberekDictionary();
        StringBuilder rows = new StringBuilder("case_id\tunit\tkey\tdilbaz\tdilbaz_flag\tzemberek\n");
        for (Input input : inputs) {
            boolean paired = BenchmarkScore.hasReference(input.CategoryID);
            String key = BenchmarkScore.normalize(input.Column1);
            String flag = input.CategoryID.equals("IS_BI_SI") ? "IS_B_SI" : input.CategoryID;
            rows.append(input.id).append('\t').append(paired ? "reference" : "surface").append('\t')
                .append(key).append('\t').append(dilbaz.containsKey(key) ? 1 : 0).append('\t')
                .append(!paired ? "NA" : dilbaz.getOrDefault(key, Set.of()).contains(flag) ? "1" : "0")
                .append('\t').append(zemberek.contains(key) ? 1 : 0).append('\n');
        }
        RunJournal.writeOnce(out.resolve("membership.tsv"), rows.toString());
    }
}
