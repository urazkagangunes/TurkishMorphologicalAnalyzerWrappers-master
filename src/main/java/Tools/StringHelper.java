package Tools;

import org.apache.commons.lang3.StringUtils;

/*
TODO: Move to core.
 */
public class StringHelper {

    public static String RemoveLastChars(String str, int nrOfChars){
        if(StringUtils.isEmpty(str)) return str;
        if(nrOfChars > str.length()) nrOfChars = str.length();
        return str.substring(0,str.length()-nrOfChars);
    }
}
