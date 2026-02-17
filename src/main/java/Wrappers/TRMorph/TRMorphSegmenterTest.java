package Wrappers.TRMorph;

import org.junit.Test;

import static org.junit.Assert.*;

public class TRMorphSegmenterTest {

    @Test
    public void extractSegments_FullExpr_Segment() throws Exception {
        TRMorphSegmenter segmenter = new TRMorphSegmenter();
        String[] segments = segmenter.ExtractSegments("ahval<N><0><V><cpl:pres><3p>");
        assertEquals("ahval",segments[0]);
        assertEquals("N",segments[1]);
        assertEquals("cpl:pres",segments[4]);
        assertEquals("3p",segments[5]);
    }
}