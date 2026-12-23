import Wrappers.MorTur.MorTurSegmenter;
import org.junit.Test;

import static org.junit.Assert.*;

public class MorTurSegmenterTest {
    private final MorTurSegmenter parser = new MorTurSegmenter();

    @Test public void handlesEverySupportedRootMarkerWithoutReadingTags() {
        String[][] cases = {
                {"kita{rP}", "kitap"}, {"gi{rT}", "git"}, {"aya{rK}", "ayak"}, {"ağa{rÇ}", "ağaç"},
                {"ağ{synIn}z", "ağız"}, {"ac{synİn}z", "aciz"}, {"bur{synUn}n", "burun"},
                {"gön{synÜn}l", "gönül"}, {"ay{synIv}r", "ayır"}, {"dev{synİv}r", "devir"},
                {"kav{synUv}r", "kavur"}, {"d{E}", "de"}, {"y{E}", "ye"},
                {"aşev{ncİ}", "aşevi"}, {"işadam{ncI}", "işadamı"},
                {"x{ncU}", "xu"}, {"x{ncÜ}", "xü"},
                {"alko{rEÜ}l", "alkol"}, {"saa{rEİ}t", "saat"},
                {"nak{rAI}{synIn}ş", "nakış"}, {"kav{rAU}{synUv}r", "kavur"},
                {"kay{synIn}{rP}", "kayıp"}, {"vak{rEİ}{synİn}t", "vakit"},
                {"hakk{DOUB}", "hak"}, {"af{DOUB}", "af"}, {"sırr{DOUB}", "sır"},
                {"abajur", "abajur"}, {"İzmir", "İzmir"}, {"hakk", "hakk"}
        };
        for (String[] row : cases) {
            assertEquals(row[0], row[1], parser.ExtractRoot(row[0]));
            assertEquals(row[0], row[1], parser.ExtractRoot(" " + row[0] + "<NOM><Tag:{other}> "));
        }
    }

    @Test public void unsupportedOrBrokenMarkersNeverSupplyAFalsePrefix() {
        for (String stem : new String[]{"a{bad}b", "a{synÜv}r", "a{", "a}", "{DOUB}", "a{DOUB}b", "a{}",
                "a{{rK}}", "a{rK}b{bad}c", "{rEİ}"}) {
            assertNull(stem, parser.ExtractRoot(stem + "<NOM>"));
        }
        assertNull(parser.ExtractRoot(null));
        assertEquals("", parser.ExtractRoot("  "));
        assertEquals("", parser.ExtractRoot("<NOM>"));
    }
}
