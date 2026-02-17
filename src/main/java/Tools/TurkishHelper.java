package Tools;

import java.util.Locale;

public class TurkishHelper {

    protected static String _LocaleLangCode = "TR-tr";

    public Locale GetLocale(){
        return Locale.forLanguageTag(_LocaleLangCode);
    }
    /*
    Türkçe için en uygun locale kodunu döndürür (TR-tr).
     */
    public String GetLocaleLangCode(){
        return _LocaleLangCode;
    }

    public String ToLowerCaseTR(String str){
        return str.toLowerCase(GetLocale());
    }
    public Character ToLowerCaseTR(Character c){
        //'a','e','i','ı','u','ü','o','ö','â','î','û','ê'
        if (c == 'A') return 'a';
        if (c == 'E') return 'e';
        if (c == 'İ') return 'i';
        if (c == 'I') return 'ı';
        if (c == 'U') return 'u';
        if (c == 'Ü') return 'ü';
        if (c == 'O') return 'o';
        if (c == 'Ö') return 'ö';
        return Character.toLowerCase(c);
    }

    public String NormalizeAccentChars(String word){
        return word.replace('â','a').replace('î','i').replace('û','u').replace('ê','e');
    }
}
