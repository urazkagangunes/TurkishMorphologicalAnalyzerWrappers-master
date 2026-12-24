import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class BenchmarkLexiconsTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void reproduceWordListKeysWithoutParsing() throws Exception {
        Path out = temp.getRoot().toPath().resolve("word-lists");
        MainExcelLlamaParseOnly.main(new String[]{"--wordlist-lexicons", out.toString()});
        List<String> expected = Files.readAllLines(Paths.get("docs/llm/archive/wordlist-source/java-keys.tsv"));
        assertEquals(37, expected.size());
        assertEquals(expected, Files.readAllLines(out.resolve("java-keys.tsv")));
    }

    @Test public void reproduceEveryPublishedLexicalLookupWithoutParsing() throws Exception {
        Path out = temp.getRoot().toPath().resolve("lexicons");
        MainExcelLlamaParseOnly.main(new String[]{"--benchmark-lexicons", out.toString()});
        List<String> actual = Files.readAllLines(out.resolve("membership.tsv"));
        List<String> published = Files.readAllLines(Paths.get("docs/llm/archive/origin/cases.tsv"));
        assertEquals(28901, actual.size());
        assertEquals(published.size(), actual.size());
        assertEquals("case_id\tunit\tkey\tdilbaz\tdilbaz_flag\tzemberek", actual.get(0));
        for (int i = 1; i < published.size(); i++) {
            String[] row = published.get(i).split("\t", -1);
            assertEquals(row[0], String.join("\t", row[0], row[3], row[4], row[7], row[8], row[9]), actual.get(i));
        }
    }
}
