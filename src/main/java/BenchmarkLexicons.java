import Tests.BenchmarkScore;
import Tests.LlamaParseOnlyRunner.Input;
import zemberek.morphology.lexicon.DictionaryItem;
import zemberek.morphology.lexicon.RootLexicon;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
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

    static void snapshot(List<Input> inputs, Path out) throws Exception {
        byte[] words = checked(D, "8953bca0893b8970f6f6d543177bb7ed604352a5c8f45dfef7c265e01719e84a");
        checked(Z, "33dd79134112f5ee3153b4bddb64c22e229444448835d486a94fa189985d0ef1");
        Map<String, Set<String>> dilbaz = new HashMap<>();
        for (String line : new String(words, StandardCharsets.UTF_8).split("\\R")) {
            String[] fields = line.trim().split("\\s+");
            if (!fields[0].isEmpty()) {
                dilbaz.computeIfAbsent(BenchmarkScore.normalize(fields[0]), k -> new HashSet<>())
                        .addAll(Arrays.asList(fields).subList(1, fields.length));
            }
        }
        Set<String> zemberek = new HashSet<>();
        for (DictionaryItem item : RootLexicon.getDefault()) {
            zemberek.add(BenchmarkScore.normalize(item.normalizedLemma()));
        }
        if (zemberek.isEmpty()) throw new IOException("Empty Zemberek inventory");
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
