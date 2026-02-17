package Wrappers.ITU;

//http://web.itu.edu.tr/gulsenc/papers/itunlp.pdf
//http://tools.nlp.itu.edu.tr/

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import org.apache.http.HttpResponse;
import org.apache.http.NameValuePair;
import org.apache.http.client.HttpClient;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.DefaultHttpClient;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.List;

/*
ITU API does not respond stable. It seems like there is a non-stable caching module on the server. It does not run deterministically. Same request could end with different string results. Sometimes even non-relevant results.
 */
public class ITUAPIWrapper implements IExternalMorphologicalAnalyzer {

    @Override
    public void Init() {
        //
    }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        WordAnalyses[] analyses = new WordAnalyses[words.size()];
        String input = "gözlükçü";

        HttpClient client = new DefaultHttpClient();
        HttpPost post = new HttpPost("http://tools.nlp.itu.edu.tr/SimpleApi");
        List<NameValuePair> parameters = new ArrayList<NameValuePair>(3);
        parameters.add(new BasicNameValuePair("tool", "morphanalyzer"));
        parameters.add(new BasicNameValuePair("input", input));
        parameters.add(new BasicNameValuePair("token", "AhTQpqPTA9iqcGFvlyaidkb7TxyVmu0l"));        //TODO: Manage token api.

        try {
            post.setEntity(new UrlEncodedFormEntity(parameters, "UTF-8"));
        } catch (UnsupportedEncodingException e) {
            e.printStackTrace();
        }
        HttpResponse resp = null;
        try {
            resp = client.execute(post);
        } catch (IOException e) {
            e.printStackTrace();
        }

        try {
            String raw = EntityUtils.toString(resp.getEntity());
            String[] single = raw.split("\\n");
            System.out.println(raw);
        } catch (IOException e) {
            e.printStackTrace();
        }
        return null;        //TODO:
    }
}
