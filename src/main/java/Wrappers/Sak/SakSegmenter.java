package Wrappers.Sak;

import org.apache.commons.lang3.StringUtils;

public class SakSegmenter {

    //('Aba\xc3\xa7[Noun]+[Prop]+[A3sg]+[Pnon]+[Nom]', 12.646484375)
    public String[] ExtractSegments(String expr){
        String cleaned = StringUtils.substringsBetween(expr,"'","'")[0];
        cleaned = ReplaceTurkishChars(cleaned);
        return StringUtils.split(cleaned,"[]+-");
    }
    public String ReplaceTurkishChars(String expr){
        expr = expr.replace("\\xc3\\xa7","ç");
        expr = expr.replace("\\xc3\\xbc","ü");
        expr = expr.replace("\\xc5\\x9f","ş");
        expr = expr.replace("\\xc4\\x9f","ğ");
        expr = expr.replace("\\xc4\\xb1","ı");
        expr = expr.replace("\\xc3\\xa2","â");
        expr = expr.replace("\\xc3\\xb6","ö");

        //uppers--TODO: Baş harfleri de küçük döndürmüş Sak. şimdilik gerek yok.
        //expr = expr.replace("\\xc3\\xa7","Ç");
        return expr;
    }


}
