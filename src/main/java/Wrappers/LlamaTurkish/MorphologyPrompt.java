package Wrappers.LlamaTurkish;

import com.google.gson.JsonObject;

import java.util.List;

/** Matched demonstrations. The single example is always the first item of the paired set. */
public enum MorphologyPrompt {
    ZERO(List.of()),
    ONE_A(Sets.A.subList(0, 1)), ONE_B(Sets.B.subList(0, 1)), ONE_C(Sets.C.subList(0, 1)),
    FEW_A(Sets.A), FEW_B(Sets.B), FEW_C(Sets.C);

    public static final String SYSTEM = String.join("\n",
            "You are a Turkish morphological analyzer. Analyze exactly one token.",
            "Return only one JSON object with exactly two fields: parsed (boolean) and expression (string).",
            "If analyzable, set parsed to true and return one best analysis in expression.",
            "Use a lowercase Turkish lemma followed by + and uppercase morphological tags separated by +.",
            "Use ^DB for derivational boundaries. Mark plausible proper names with NOUN and PROP.",
            "If not analyzable or not confident, set parsed to false and expression to the empty string.",
            "Do not output placeholders, markdown, or explanations.");

    public final List<Example> examples;

    MorphologyPrompt(List<Example> examples) {
        this.examples = examples;
    }

    public String user(String token) {
        StringBuilder text = new StringBuilder();
        for (Example example : examples) {
            text.append("Token: ").append(example.token).append("\nOutput: ")
                    .append(example.output()).append("\n\n");
        }
        return text.append("Token: ").append(token).append("\nOutput:").toString();
    }

    public static final class Example {
        public final String token;
        public final String expression;

        private Example(String token, String expression) {
            this.token = token;
            this.expression = expression;
        }

        public JsonObject output() {
            JsonObject result = new JsonObject();
            result.addProperty("parsed", !expression.isEmpty());
            result.addProperty("expression", expression);
            return result;
        }
    }

    private static final class Sets {
        static final List<Example> A = List.of(
                new Example("haykırdım", "haykır+VERB+POS+PAST+A1SG"),
                new Example("portakal", "portakal+NOUN+A3SG+PNON+NOM"),
                new Example("hastanelerde", "hastane+NOUN+A3PL+PNON+LOC"),
                new Example("elbiseden", "elbise+NOUN+A3SG+PNON+ABL"),
                new Example("kanepem", "kanepe+NOUN+A3SG+P1SG+NOM"),
                new Example("yutkunmadı", "yutkun+VERB+NEG+PAST+A3SG"),
                new Example("qzxv", ""));
        static final List<Example> B = List.of(
                new Example("yalvardım", "yalvar+VERB+POS+PAST+A1SG"),
                new Example("mandalina", "mandalina+NOUN+A3SG+PNON+NOM"),
                new Example("pencerelerde", "pencere+NOUN+A3PL+PNON+LOC"),
                new Example("çorbadan", "çorba+NOUN+A3SG+PNON+ABL"),
                new Example("sürahim", "sürahi+NOUN+A3SG+P1SG+NOM"),
                new Example("çırpınmadı", "çırpın+VERB+NEG+PAST+A3SG"),
                new Example("wqzx", ""));
        static final List<Example> C = List.of(
                new Example("getirdim", "getir+VERB+POS+PAST+A1SG"),
                new Example("tencere", "tencere+NOUN+A3SG+PNON+NOM"),
                new Example("sandalyelerde", "sandalye+NOUN+A3PL+PNON+LOC"),
                new Example("şeftaliden", "şeftali+NOUN+A3SG+PNON+ABL"),
                new Example("taburem", "tabure+NOUN+A3SG+P1SG+NOM"),
                new Example("homurdanmadı", "homurdan+VERB+NEG+PAST+A3SG"),
                new Example("xvqz", ""));
    }
}
