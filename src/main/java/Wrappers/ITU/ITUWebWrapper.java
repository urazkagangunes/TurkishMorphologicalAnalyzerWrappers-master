package Wrappers.ITU;

import Syntax.Segmenters.CharSegmenter;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpEntity;
import org.apache.http.HttpHeaders;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ByteArrayEntity;
import org.apache.http.impl.client.HttpClientBuilder;
import org.apache.http.util.EntityUtils;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.util.List;

public class ITUWebWrapper implements IExternalMorphologicalAnalyzer {

    private int MilisecondsBetweenRequests = 0;

    public ITUWebWrapper(int milisecondsBetweenRequests) {
        MilisecondsBetweenRequests = milisecondsBetweenRequests;
    }
    public ITUWebWrapper() {
    }

    private final String USER_AGENT = "Mozilla/5.0 (Windows NT 6.1; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/67.0.3396.99 Safari/537.36";
    private String JSESSIONID = null;     //4F35103CD3CF76A34FF9705603FAA204        //TODO: Session should be cached for some minutes 10,20. It should not be cached forever.

    @Override
    public void Init() {
//        /
    }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {     //TODO: Birden fazla word'ü aynı anda göndermenin yolunu bulamadım.
        //Caching
//        if (JSESSIONID == null){
//            FetchSessionID();
//            if (StringUtils.isEmpty(JSESSIONID)) throw new RuntimeException("There is a problem with getting JSESSIONID in initial fetching.");
//        }
        FetchSessionID();       //Checks for SessionID on before every request. REquires session id cache mechanism to reduce roundtrips.

        //Fetch Expressions for Words
        WordAnalyses[] analyses = new WordAnalyses[words.size()];
        int i =0;
        for (String word : words) {
            String[] parseStrs = FetchWord(word);
            WordParse[] parses = new WordParse[parseStrs.length];
            int parseIndex = 0;
            for (String parseStr : parseStrs) {
                WordParse parse = new WordParse(parseStr);
                if(!StringUtils.isEmpty(parseStr)) parse.Root = new CharSegmenter('+').Segment(parseStr.toString())[0];
                parses[parseIndex] = parse;
                parseIndex++;
            }
            analyses[i] = new WordAnalyses(word, parses);
            i++;
        }
        return analyses;
    }

    protected void FetchSessionID(){
        HttpClient client = HttpClientBuilder.create().build();
        HttpPost post = new HttpPost("http://tools.nlp.itu.edu.tr/MorphAnalyzer");
        //HttpPost post = new HttpPost("http://localhost:8888");      //fiddler'dan gönderdiği paketi görebilmek için şu adrese post et: http://localhost:8888

        Sleep();
        System.out.println("About to fetch JSESSIONID from " + post.getURI());

        //Headers
        post.addHeader("Upgrade-Insecure-Requests","1");
        post.addHeader(HttpHeaders.USER_AGENT,USER_AGENT);

        try {
            HttpResponse response = client.execute(post);
            String setCookie = response.getFirstHeader("Set-Cookie").getValue();
            JSESSIONID = StringUtils.substringsBetween(setCookie,"JSESSIONID=",";")[0];
            System.out.println("JSESSIONID: " + JSESSIONID);
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("Fetch edilemedi.");
        }
    }

    protected String[] FetchWord(String word){
        HttpClient client = HttpClientBuilder.create().build();
        HttpPost post = new HttpPost("http://tools.nlp.itu.edu.tr/MorphAnalyzer");
        //HttpPost post = new HttpPost("http://localhost:8888");      //fiddler'dan gönderdiği paketi görebilmek için şu adrese post et: http://localhost:8888

        System.out.println("About to fetch word '" + word + "' from " + post.getURI());

        Sleep();

        //Headers
        post.addHeader(HttpHeaders.CONTENT_TYPE,"application/x-www-form-urlencoded");
        post.addHeader("Upgrade-Insecure-Requests","1");
        post.addHeader(HttpHeaders.USER_AGENT,USER_AGENT);
        post.addHeader("Cookie","JSESSIONID=" + JSESSIONID);     //Session'ın arad bir expire olma problemi var. Önce anasayfaya req atıp session'ı takip etmek gerek.

        //body
        String body = "input=" + word + "&output";
        try {
            HttpEntity entity = new ByteArrayEntity(body.getBytes("UTF-8"));
            post.setEntity(entity);
        } catch (UnsupportedEncodingException e) {
            e.printStackTrace();
        }

        try {
            HttpResponse response = client.execute(post);
            String rawHtml = EntityUtils.toString(response.getEntity());
            String expr = ParseExpr(rawHtml);
            String[] segments = expr.split("\r\n");
            String[] parses = segments[1].split(" ");
            String[] result = new String[parses.length-1];
            for (int i = 0; i <result.length ; i++) {
                result[i] =parses[i+1];
            }
            //System.out.println("Fetched expr: " + expr);
            return result;
        } catch (Exception e) {
            throw new RuntimeException("Fetch operation failed", e);
        }
    }

    protected void Sleep(){
        if(MilisecondsBetweenRequests == 0) return;

        try {
            System.out.println("Gonna sleep for " + MilisecondsBetweenRequests + " miliseconds..");
            Thread.sleep(MilisecondsBetweenRequests);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }

    protected String ParseExpr(String html) throws IOException {
        Document doc = Jsoup.parse(html);
        Elements textAreas = doc.select("textarea");
        return textAreas.get(1).ownText();
    }
}
