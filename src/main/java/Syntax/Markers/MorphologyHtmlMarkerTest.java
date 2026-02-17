package Syntax.Markers;

import com.google.common.collect.Sets;

import static org.junit.Assert.*;

public class MorphologyHtmlMarkerTest {

    @org.junit.Test
    public void Mark_MatchingTagDiffCases_WrapWithElement() throws Exception {
        MorphologyHtmlMarker marker = new MorphologyHtmlMarker("pos","span", Sets.newHashSet("noun","verb","pnoun","adj","adv"));
        String actual = marker.MarkMatchingMTags("oku+VERB+POS+PAST+A1SG");
        assertEquals("oku+<span class='verb'>VERB</span>+POS+PAST+A1SG",actual);
    }

//    @org.junit.Test
//    public void Mark_MatchingTagDiffCases_WrapWithElement11() throws Exception {
//        MorphologyHtmlMarker marker = new MorphologyHtmlMarker("pos","span", Sets.newHashSet("noun","verb","pnoun","adj","adv"));
//        String actual = marker.MarkMatchingMTags("hokkabaz+Adj");
//        assertEquals("hokkabaz+<span class='adj'>Adj</span>",actual);
//    }

}