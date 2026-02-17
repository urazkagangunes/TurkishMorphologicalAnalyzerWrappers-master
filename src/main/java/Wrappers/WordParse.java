package Wrappers;

public class WordParse {
    public String Expression;
    public String Root;

    public WordParse(String expression, String root) {
        Expression = expression;
        Root = root;
    }

    public WordParse(String expression) {
        Expression = expression;
    }

    @Override
    public String toString(){
        return Expression;
    }
}
