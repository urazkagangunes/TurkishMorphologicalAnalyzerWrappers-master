package Wrappers.Sak;

import org.junit.Test;

import static org.junit.Assert.*;

public class SakSegmenterTest {

    @Test
    public void extractSegments_full_segment() throws Exception {
        SakSegmenter segmenter = new SakSegmenter();
        String[] segments = segmenter.ExtractSegments("('Aba\\xc3\\xa7[Noun]+[Prop]+[A3sg]+[Pnon]+[Nom]', 12.646484375)");
        assertEquals("Abaç",segments[0]);
        assertEquals("Noun",segments[1]);
        assertEquals("A3sg",segments[3]);
        assertEquals("Nom",segments[5]);
    }

    @Test
    public void ReplaceTurkishChars_LowerTurkishChars_Replace() throws Exception {
        SakSegmenter segmenter = new SakSegmenter();
        String actual = segmenter.ReplaceTurkishChars("\\xc3\\xa7 \\xc3\\xbc \\xc5\\x9f \\xc4\\x9f \\xc4\\xb1 \\xc3\\xa2 \\xc3\\xb6");
        assertEquals("ç ü ş ğ ı â ö",actual);
    }
    //@Test     //Upper senaryoya gerek yok.
    public void ReplaceTurkishChars_UpperTurkishChars_Replace() throws Exception {
        SakSegmenter segmenter = new SakSegmenter();
        String actual = segmenter.ReplaceTurkishChars("\\xc3\\xa7");
        assertEquals("Ç",actual);
    }
}