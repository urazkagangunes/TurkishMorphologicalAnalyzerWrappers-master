package Syntax.Markers;

import Syntax.Segmenters.CharSegmenter;
import org.apache.commons.lang3.StringUtils;

import java.util.HashSet;
import java.util.Set;

public class MorphologyHtmlMarker {

    public Set<String> MTags = new HashSet<>();
    public String WrapperElement;
    public String MTagType;     //TODO: REdundant. Dedice how to treat various type of mtags!

    public CharSegmenter Segmenter = new CharSegmenter();

    public MorphologyHtmlMarker(String mTagType, String wrapperElement, Set<String> mTags) {
        MTags = mTags;
        WrapperElement = wrapperElement;
        MTagType = mTagType;
    }

    public MorphologyHtmlMarker(String mTagType, Set<String> mtags) {
        MTagType = mTagType;
        MTags = mtags;
        WrapperElement = "span";
    }

    public void ClearAll(){
        MTags.clear();
    }

    /*Marks matching mTags with wrapping elements*/     //TODO: casing.
    public String MarkMatchingMTags(String expr){
        String[] segments = Segmenter.Segment(expr);
        int segmentIndex = 0;
        for (String segment : segments) {
            String sCode = segment.toLowerCase();
            for (String mTag : MTags) {
                String mTagCode = mTag.toLowerCase();
                if (mTagCode.equals(sCode)){
                    String wrapped = WrapWithElement(segment);
                    segments[segmentIndex] = wrapped;
                }
            }
            segmentIndex++;
        }
        return StringUtils.join(segments,Segmenter.Seperator);
    }

    protected String WrapWithElement(String segment){
        //<span class=''>val</span>
        String opener = "<" + WrapperElement + " class='" + segment.toLowerCase() + "'>";
        String content = segment;
        String closer = "</" + WrapperElement + ">";
        return opener+content+closer;
    }
}
