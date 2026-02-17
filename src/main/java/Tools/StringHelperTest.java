package Tools;

import org.apache.commons.lang3.StringUtils;
import org.junit.Test;

import static org.junit.Assert.*;

/*
TODO: Move to core.
 */
public class StringHelperTest {

    @Test
    public void removeLastChars_RemoveLast_Remove() throws Exception {
        String actual = StringHelper.RemoveLastChars("adaçayı",1);
        assertEquals("adaçay",actual);
    }
    @Test
    public void removeLastChars_NoRemove_ReturnTheSame() throws Exception {
        String actual = StringHelper.RemoveLastChars("adaçayı",0);
        assertEquals("adaçayı",actual);
    }
    @Test
    public void removeLastChars_RemoveTwo_RemoveTwo() throws Exception {
        String actual = StringHelper.RemoveLastChars("adaçayı",2);
        assertEquals("adaça",actual);
    }
    @Test
    public void removeLastChars_EmptyString_ReturnEmpty() throws Exception {
        String actual = StringHelper.RemoveLastChars("",2);
        assertEquals("",actual);
    }
    @Test
    public void removeLastChars_NullString_ReturnNull() throws Exception {
        String actual = StringHelper.RemoveLastChars(null,2);
        assertEquals(null,actual);
    }
    @Test
    public void removeLastChars_RemoveAll_ReturnEmpty() throws Exception {
        String actual = StringHelper.RemoveLastChars("ada",3);
        assertEquals("",actual);
    }
    @Test
    public void removeLastChars_ShorterThanCharsToRemove_RemoveAsYouCan() throws Exception {
        String actual = StringHelper.RemoveLastChars("ada",4);
        assertEquals("",actual);
    }
}