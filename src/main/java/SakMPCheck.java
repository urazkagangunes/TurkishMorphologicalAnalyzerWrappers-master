import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** A fixed, opt-in compatibility check. These are archive block numbers, not benchmark IDs. */
final class SakMPCheck {
    static final List<String> TOKENS = List.of("Aada", "İstanbul", "Hakkı", "abcler", "affı", "ağacı",
            "gidiyor", "diyor", "göğsü", "ahengi");
    private static final int[] BLOCKS = {1, 8874, 7712, 19062, 21221, 21312, 27625, 27969, 29111, 29245};
    private static final String REFERENCE = "41bc28710731d583e863f2ccef0925374042c207c8802cbfe8d4799079e2f06b";
    private static final Path ARCHIVE = Paths.get("Resources/Sak/Cases1-parsed.txt");

    private SakMPCheck() { }

    static void run(Path out, JsonObject meta, IExternalMorphologicalAnalyzer system) throws IOException {
        String[] blocks = new String(Files.readAllBytes(ARCHIVE), StandardCharsets.UTF_8)
                .replace("\r\n", "\n").split("\n\n");
        List<String> expected = new ArrayList<>();
        for (int block : BLOCKS) expected.add(blocks[block - 1] + "\n\n");
        if (!REFERENCE.equals(RunJournal.hash(String.join("", expected)))) throw new IOException("Sak reference changed");
        meta.addProperty("archive", ARCHIVE.toString());
        meta.addProperty("archive_sha256", RunJournal.hash(ARCHIVE));
        meta.addProperty("reference_sha256", REFERENCE);
        meta.addProperty("batch", 5);
        StringBuilder table = new StringBuilder("block\ttoken\tstatus\tcandidates\texact\n");
        StringBuilder nativeText = new StringBuilder();
        int matches = 0, candidates = 0;
        for (int first = 0; first < TOKENS.size(); first += 5) {
            List<String> batch = TOKENS.subList(first, first + 5);
            WordAnalyses[] results = system.Analyze(batch);
            if (results.length != batch.size()) throw new IOException("Wrong SakMP result count");
            for (int j = 0; j < batch.size(); j++) {
                int i = first + j;
                WordAnalyses result = results[j];
                if (!batch.get(j).equals(result.Word)) throw new IOException("Unexpected SakMP token");
                StringBuilder record = new StringBuilder(result.Word).append('\n');
                for (WordParse parse : result.Parses) record.append(parse.Expression).append('\n');
                String text = record.append('\n').toString();
                nativeText.append(text);
                boolean exact = expected.get(i).equals(text);
                if (exact) matches++;
                candidates += result.Parses.length;
                table.append(BLOCKS[i]).append('\t').append(result.Word).append('\t').append(result.status())
                        .append('\t').append(result.Parses.length).append('\t').append(exact).append('\n');
            }
        }
        meta.addProperty("actual_sha256", RunJournal.hash(nativeText.toString()));
        meta.addProperty("matched", matches);
        meta.addProperty("expected", TOKENS.size());
        meta.addProperty("candidates", candidates);
        RunJournal.writeOnce(out.resolve("native.txt"), nativeText.toString());
        RunJournal.writeOnce(out.resolve("comparison.tsv"), table.toString());
        RunJournal.writeOnce(out.resolve("manifest.json"), new GsonBuilder().setPrettyPrinting().create().toJson(meta) + "\n");
        System.out.println("SakMP archive matches " + matches + "/" + TOKENS.size() + ", candidates " + candidates);
        if (matches != TOKENS.size()) throw new IOException("SakMP differs from the archive. Inspect " + out);
    }
}
