package Syntax.Segmenters;

import org.junit.Test;

import static org.junit.Assert.*;

public class CharSegmenterTest {

    @Test
    public void Segment_SingleCharNoSpaces_Segment() throws Exception {
        CharSegmenter segmenter = new CharSegmenter('+');
        String[] actual = segmenter.Segment("oku+VERB+POS+PAST+A1SG");
        assertEquals(5,actual.length);
        assertEquals("oku",actual[0]);
        assertEquals("A1SG",actual[4]);
    }
}