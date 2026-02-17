package Wrappers.TRMorph;

import org.apache.commons.lang3.StringUtils;

public class TRMorphSegmenter {

    public TRMorphSegmenter() {
    }

    public String[] ExtractSegments(String expr){
        //ahval<N><0><V><cpl:pres><3p>
        String[] segm = StringUtils.split(expr,"<>");
        return segm;
    }

}
