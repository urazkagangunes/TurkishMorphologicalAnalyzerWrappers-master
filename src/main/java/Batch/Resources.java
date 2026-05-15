package Batch;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class Resources {

    private static final String ROOT =
            System.getProperty("user.dir") + File.separator;

    public static String GetResourcesRoot() {
        ConsoleLogger.log("ProjectRoot: " + ROOT);
        return ROOT;
    }

    public static String GetCorpusPath(String corpusName) {
        Path p1 = Paths.get(ROOT, "Datas", corpusName + ".cor");
        if (Files.exists(p1)) return p1.toString();

        Path p2 = Paths.get(ROOT, "Datas", corpusName + ".txt");
        if (Files.exists(p2)) return p2.toString();

        Path p3 = Paths.get(ROOT, "Resources", "Corpus", corpusName + ".cor");
        if (Files.exists(p3)) return p3.toString();

        return p1.toString();
    }

    public static String GetLexiconRoot() {
        return ROOT + "Resources" + File.separator + "Morphology" + File.separator + "Lexicon" + File.separator;
    }

    public static String GetLexiconPath(String name) {
        return GetLexiconRoot() + name + ".txt";
    }
}