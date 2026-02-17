package Tests;

import org.apache.commons.lang3.StringUtils;

public class TestCase {

    public String getCaseName(){
        return this.toString();
    }
    public String CategoryID;

    public String Column1;
    public String Column2;
    //public String Column3;

    public TestCase(String column1, String column2, String categoryID) {
        Column1 = column1;
        Column2 = column2;
        CategoryID = categoryID;
    }

    public TestCase() {
    }

    @Override
    public String toString(){
        String r = Column1;
        if(!StringUtils.isEmpty(Column2)) r += " | " + Column2;
        //if(!StringUtils.isEmpty(Column3)) r += " | " + Column3;
        return r;
    }
}
