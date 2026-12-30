import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.Sak.SakOfflineWrapper;
import Wrappers.WordAnalyses;
import com.google.gson.JsonObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

public class SakMPCheckTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void tenRecordCheckDetectsCandidateReorderingEvenWithIdenticalCounts() throws Exception {
        SakOfflineWrapper fixture = new SakOfflineWrapper("Resources/Sak/Cases1-parsed.txt");
        Path dir = temp.newFolder().toPath();
        JsonObject meta = new JsonObject();
        SakMPCheck.run(dir, meta, fixture);
        assertEquals(10, meta.get("matched").getAsInt());
        assertEquals(23, meta.get("candidates").getAsInt());
        assertEquals(meta.get("reference_sha256").getAsString(), RunJournal.hash(dir.resolve("native.txt")));
        assertEquals(11, Files.readAllLines(dir.resolve("comparison.tsv")).size());

        JsonObject changed = new JsonObject();
        List<String> seen = new ArrayList<>();
        IExternalMorphologicalAnalyzer reordered = new IExternalMorphologicalAnalyzer() {
            public void Init() { }
            public WordAnalyses[] Analyze(List<String> words) {
                assertEquals(5, words.size());
                seen.addAll(words);
                WordAnalyses[] rows = fixture.Analyze(words);
                for (WordAnalyses row : rows) {
                    if (row.Word.equals("Hakkı")) Collections.reverse(Arrays.asList(row.Parses));
                }
                return rows;
            }
        };
        assertThrows(IOException.class, () -> SakMPCheck.run(temp.newFolder().toPath(), changed, reordered));
        assertEquals(SakMPCheck.TOKENS, seen);
        assertEquals(9, changed.get("matched").getAsInt());
        assertEquals(23, changed.get("candidates").getAsInt());
    }
}
