package Wrappers.MorTur;

public class MorTurSegmenter {

    // örn: saa{rEİ}t<NOM><Num:Sg>... -> saa
    // (Bu root eşleştirmeyi “adil olsun” diye büyütmüyoruz; sadece ilk kök kısmını çıkarıyoruz.)
    public String ExtractRoot(String expr) {
        if (expr == null) return null;
        String s = expr.trim();
        if (s.isEmpty()) return s;

        int lt = s.indexOf('<');
        if (lt > 0) s = s.substring(0, lt);

        int brace = s.indexOf('{');
        if (brace > 0) s = s.substring(0, brace);

        return s.trim();
    }
}