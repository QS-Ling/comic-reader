package app.jingman.reader;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;

public class BaoziImageTest {
    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static class Reply extends HttpURLConnection {
        final int code;
        final byte[] body;
        Reply(URL u, int code, byte[] body) { super(u); this.code = code; this.body = body; }
        public int getResponseCode() { return code; }
        public String getContentType() { return "image/webp"; }
        public InputStream getInputStream() { return new ByteArrayInputStream(body); }
        public void connect() {}
        public void disconnect() {}
        public boolean usingProxy() { return false; }
    }

    public static void main(String[] args) throws Exception {
        ImageLoader.ConnectionFactory original = ImageLoader.connections;
        List<Reply> requests = new ArrayList<>();
        String baoziImg = "https://s1.baozicdn.com/w640/scomic/test-book/0/0-abcd/1.jpg";
        String qimanImg = "https://c-nd3-1.6wm.top/coco/14/test.webp";
        byte[] realBytes = new byte[]{9, 8, 7, 6};
        try {
            ImageLoader.clearCache();
            ImageLoader.chapters = null;
            ImageLoader.connections = u -> {
                Reply r = new Reply(u, 200, realBytes);
                requests.add(r);
                return r;
            };
            ImageLoader.Result bz = ImageLoader.load(baoziImg);
            check(Arrays.equals(bz.bytes, realBytes), "Baozi image bytes loaded");
            check((BaoziSource.ORIGIN + "/").equals(requests.get(0).getRequestProperty("Referer")), "Baozi image sends Baozi origin Referer");
            check(requests.get(0).getRequestProperty("Origin") == null, "Baozi image omits Origin");
            check(BaoziSource.USER_AGENT.equals(requests.get(0).getRequestProperty("User-Agent")), "Baozi image uses Baozi UA");

            ImageLoader.load(qimanImg);
            check(requests.get(1).getRequestProperty("Referer") == null, "Qiman direct image still omits Referer");

            // Verify live image download via ImageLoader if --live is passed
            if (args.length > 0 && "--live".equals(args[0])) {
                ImageLoader.connections = original;
                ImageLoader.clearCache();
                ImageLoader.Result live = ImageLoader.load("https://s1.baozicdn.com/w640/scomic/silingfashiwojishitianzai-mantudezhuyuanzhuheiniaoshe/0/0-fecr/1.jpg");
                check(live.bytes.length > 40000 && !ImageLoader.isPlaceholder(live.bytes), "Live Baozi image is real comic panel, len=" + live.bytes.length);
                System.out.println("Live Baozi image passed: len=" + live.bytes.length + " mime=" + live.mime);
            }
            System.out.println("Baozi image tests passed: Referer header, Qiman isolation.");
        } finally {
            ImageLoader.connections = original;
            ImageLoader.chapters = null;
            ImageLoader.clearCache();
        }
    }
}
