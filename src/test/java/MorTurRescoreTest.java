import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.Assert.*;

public class MorTurRescoreTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void archivedReplayPreservesOrderAndRejectsEditedCandidates() throws Exception {
        List<Input> inputs = new LlamaParseOnlyRunner("Resources/Tests/cases3.xlsx").loadInputs();
        Path source = Paths.get("docs/llm/archive/mortur");
        Path out = temp.newFolder().toPath();
        MorTurRescore.compare(inputs, source).export(out);
        List<String> scores = Files.readAllLines(out.resolve("casescores.tsv"));
        assertEquals(28901, scores.size());
        assertTrue(scores.contains("IS_OA:1\tAada\tNA\t0\tfalse\tfalse\tfalse"));
        assertTrue(scores.contains("IS_UU:8\talkoller\talkol\t5\tfalse\ttrue\ttrue"));
        assertTrue(scores.contains("F_GUD:1224\tuluyor\tula\t4\ttrue\ttrue\tfalse"));
        assertTrue(scores.contains("F_GUD:1225\tuluyor\tulâ\t4\tfalse\tfalse\tfalse"));
        assertTrue(Files.readAllLines(out.resolve("comparison.tsv")).contains(
                "ALL\t28900\t5026\t313\t1657\t5.7336\t1881\t6.5087\t224\t0\t0.7751"));
        assertEquals(225, Files.readAllLines(out.resolve("changedcases.tsv")).size());
        assertTrue(Files.size(out.resolve("tables.xlsx")) > 0);

        // Same roots and outcome, different suffix. The HFST digest must still detect the edit.
        Path copy = temp.newFolder().toPath();
        for (String name : List.of("batches.tsv", "cases.tsv")) Files.copy(source.resolve(name), copy.resolve(name));
        List<String> expressions = Files.readAllLines(source.resolve("expressions.tsv"));
        expressions.set(1, expressions.get(1).replace("<Num:Sg>", "<Num:Pl>"));
        Files.write(copy.resolve("expressions.tsv"), expressions);
        IOException corrupt = assertThrows(IOException.class, () -> MorTurRescore.compare(inputs, copy));
        assertTrue(corrupt.getMessage().contains("hash mismatch in IS_UU"));
    }
}
