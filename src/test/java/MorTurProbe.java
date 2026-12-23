import Wrappers.MorTur.MorTurWrapper;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Explicit, single-batch diagnostic. Never invoked by the default test suite. */
public final class MorTurProbe {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected an isolated probe directory");
        Path folder = Paths.get(args[0]).toAbsolutePath().normalize();
        List<String> tokens = Files.readAllLines(folder.resolve("tokens.txt"));
        if (tokens.size() != 60 || new HashSet<>(tokens).size() != 60 || tokens.contains("")) {
            throw new IllegalArgumentException("Expected 60 distinct nonempty tokens");
        }
        MorTurWrapper analyzer = new MorTurWrapper(folder.toString(), "MorTurLauncher.bat");
        analyzer.KeepTempFiles = true;
        analyzer.DebugPrintLines = 0;
        analyzer.Init();
        long before = System.nanoTime();
        WordAnalyses[] results = analyzer.Analyze(tokens);
        long elapsed = System.nanoTime() - before;
        if (results.length != tokens.size()) throw new IllegalStateException("Output size mismatch");
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < results.length; i++) {
            WordAnalyses result = results[i];
            if (!tokens.get(i).equals(result.Word)) throw new IllegalStateException("Wrong token at " + i);
            if (result.Parses.length == 0) rows.add(result.Word + "\t0\tNA\tNA");
            for (int j = 0; j < result.Parses.length; j++) {
                WordParse p = result.Parses[j];
                rows.add(result.Word + "\t" + (j + 1) + "\t" + p.Root + "\t" + p.Expression);
            }
        }
        Files.write(folder.resolve("wrapper.tsv"), rows, java.nio.file.StandardOpenOption.CREATE_NEW);
        System.out.println("MorTurWrapper.Analyze elapsed nanoseconds = " + elapsed);
    }
}
