package Syntax.Segmenters;

import org.apache.commons.lang3.StringUtils;

public class CharSegmenter implements ICharSegmenter {

    public Character Seperator;

    public CharSegmenter(Character seperator) {
        Seperator = seperator;
    }

    public CharSegmenter() {
        Seperator = '+';
    }

    @Override
    public String[] Segment(String expr){
        String[] seg = StringUtils.split(expr,Seperator);
        return seg;
    }

}
