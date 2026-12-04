package app.jingman.reader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Public KK comic directories and chapter images. */
final class KkSource {
    static final String ORIGIN = "https://kkwebtoon.com";
    static final String NAME = "KK 酷看漫画";
    static final String HOME = ORIGIN + "/";
    static final String CATEGORY = ORIGIN + "/custom/category";
    private static final String HOST = "kkwebtoon.com";
    private static final String IMAGE_HOST = "s3-tbu-og.kkwebtoon.com";
    private static final Pattern COMIC = Pattern.compile("/comic/([0-9]+)");
    private static final Pattern CHAPTER = Pattern.compile("/chapter/([0-9]+)/[0-9]+");
    private static final Pattern TAG = Pattern.compile("/category/Tags/([0-9]+)");
    private static final Pattern CHAPTER_ITEM = Pattern.compile("(?is)<li\\b([^>]*)>(.*?)</li>");
    private static final Pattern LINK = Pattern.compile("(?is)<a\\b([^>]*)>");
    private static final Pattern ANCHOR = Pattern.compile("(?is)<a\\b([^>]*)>(.*?)</a>");
    private static final Pattern CHAPTER_NAME = Pattern.compile("(?is)<strong\\b[^>]*>(.*?)</strong>");
    private static final Pattern PAGE_IMAGE = Pattern.compile("(?is)<img\\b([^>]*)>");
    private static final Pattern TITLE = Pattern.compile("(?is)<h1\\b[^>]*>(.*?)</h1>");
    private static final Pattern META = Pattern.compile("(?is)<meta\\b([^>]*)>");

    private KkSource() {}

    private static URI webUri(String address) {
        String value = address.trim();
        return URI.create(value.contains("://") ? value : "https://" + value);
    }

    static boolean isUrl(String address) {
        try {
            String host = webUri(address).getHost();
            return HOST.equalsIgnoreCase(host) || ("www." + HOST).equalsIgnoreCase(host);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static String normalize(String address) {
        URI uri = webUri(address);
        String path = uri.getRawPath().replaceFirst("/$", "");
        if (path.isEmpty()) path = "/";
        if (!isUrl(address) || !"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)) {
            throw new IllegalArgumentException("KK 酷看漫画链接无效");
        }
        Matcher tag = TAG.matcher(path);
        if (tag.matches()) return ORIGIN + "/category?tags=" + tag.group(1);
        if (path.equals("/search") || path.equals("/index.php/search") || path.equals("/custom/search"))
            return searchUrl(SiteIndex.searchQuery(uri.toString()), pageNumber(uri.toString()));
        if (path.equals("/category")) {
            String tags = BaoziSource.query(uri.toString(), "tags", "");
            if (!tags.matches("[0-9]*")) throw new IllegalArgumentException("KK 酷看漫画分类无效");
            return categoryUrl(tags, pageNumber(uri.toString()));
        }
        if (path.equals("/") || path.matches("/custom/(?:update|top|category)")
                || COMIC.matcher(path).matches() || CHAPTER.matcher(path).matches()) return ORIGIN + path;
        throw new IllegalArgumentException("请输入 KK 酷看漫画的首页、分类、作品或章节链接");
    }

    static String searchUrl(String keyword) { return searchUrl(keyword, 1); }

    private static String searchUrl(String keyword, int page) {
        try {
            return ORIGIN + "/search?key=" + URLEncoder.encode(keyword.trim(), "UTF-8")
                    + (page == 1 ? "" : "&page=" + page);
        } catch (java.io.UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    private static String categoryUrl(String tags, int page) {
        return ORIGIN + "/category?tags=" + tags + (page == 1 ? "" : "&page=" + page);
    }

    private static int pageNumber(String url) {
        try { return Math.max(1, Integer.parseInt(BaoziSource.query(url, "page", "1"))); }
        catch (NumberFormatException e) { return 1; }
    }

    static boolean isComic(String address) {
        return isUrl(address) && COMIC.matcher(URI.create(normalize(address)).getPath()).matches();
    }

    static String chapterPath(String url) {
        String path = URI.create(url).getPath();
        return CHAPTER.matcher(path).matches() ? path : "";
    }

    static String comicUrl(String url) {
        Matcher chapter = CHAPTER.matcher(chapterPath(url));
        return chapter.matches() ? ORIGIN + "/comic/" + chapter.group(1) : normalize(url);
    }

    static String imageUrl(String address, boolean cover) {
        try {
            URI image = URI.create(address.startsWith("//") ? "https:" + address : address);
            return "https".equals(image.getScheme()) && IMAGE_HOST.equals(image.getHost())
                    && image.getUserInfo() == null && (image.getPort() == -1 || image.getPort() == 443)
                    && image.getFragment() == null
                    && image.getRawPath().replaceFirst("^/+", "/").startsWith(cover ? "/cover/" : "/dax/")
                    ? image.toString() : "";
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    static String fetch(String address) throws IOException {
        return read(normalize(address));
    }

    private static String read(String url) throws IOException {
        HttpURLConnection request = (HttpURLConnection) URI.create(url).toURL().openConnection();
        request.setConnectTimeout(10000);
        request.setReadTimeout(15000);
        request.setInstanceFollowRedirects(false);
        request.setRequestProperty("User-Agent", ImageLoader.USER_AGENT);
        try {
            int status = request.getResponseCode();
            if (status != 200) throw new IOException("KK 酷看漫画返回 HTTP " + status);
            try (InputStream in = request.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int size;
                while ((size = in.read(buffer)) != -1) {
                    if (out.size() + size > 4 * 1024 * 1024) throw new IOException("KK 酷看漫画页面过大");
                    out.write(buffer, 0, size);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            request.disconnect();
        }
    }

    static SiteIndex.Page browse(String address) throws IOException {
        String url = normalize(address);
        String path = URI.create(url).getPath();
        if (!path.equals("/search") && !path.equals("/category") && !url.equals(CATEGORY))
            return listing(fetch(url));

        SiteIndex.Page result = new SiteIndex.Page();
        boolean search = path.equals("/search");
        int page = pageNumber(url);
        String value = search ? SiteIndex.searchQuery(url) : BaoziSource.query(url, "tags", "");
        if (search && value.isEmpty()) return result;
        if (!search) result.filters.addAll(listing(fetch(CATEGORY)).filters);
        String endpoint = search ? "/index.php/api/data/comic?" : "/index.php/api/data/category_api?";
        String parameters = URI.create(search ? searchUrl(value) : categoryUrl(value, 1)).getRawQuery();
        try {
            JSONObject data = new JSONObject(read(ORIGIN + endpoint + parameters + "&page=" + page));
            JSONArray entries = data.optJSONArray("data");
            if (data.optInt("code") != 1 || entries == null) throw new IOException("KK 酷看漫画未返回书目");
            LinkedHashMap<String, SiteIndex.Entry> books = new LinkedHashMap<>();
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.optJSONObject(i);
                if (entry == null) continue;
                addBook(books, "/comic/" + entry.optString("id"), entry.optString("name"), entry.optString("pic"));
            }
            result.books.addAll(books.values());
            if (page > 1) result.previous = search ? searchUrl(value, page - 1) : categoryUrl(value, page - 1);
            boolean hasMore = search ? entries.length() >= 10 : page < data.optInt("total_pages", 1);
            if (hasMore && !result.books.isEmpty() && page < Integer.MAX_VALUE)
                result.next = search ? searchUrl(value, page + 1) : categoryUrl(value, page + 1);
            return result;
        } catch (JSONException e) {
            throw new IOException("KK 酷看漫画书目格式已变化", e);
        }
    }

    static SiteIndex.Page listing(String html) {
        SiteIndex.Page result = new SiteIndex.Page();
        LinkedHashMap<String, SiteIndex.Entry> books = new LinkedHashMap<>();
        Matcher links = ANCHOR.matcher(SiteIndex.safeHtml(html));
        while (links.find()) {
            String attrs = links.group(1), href = SiteIndex.attribute(attrs, "href");
            if (hasClass(attrs, "catalog-item") && TAG.matcher(href).matches()) {
                result.filters.add(new SiteIndex.Entry(normalize(ORIGIN + href), SiteIndex.text(links.group(2))));
            }
            if (!COMIC.matcher(href).matches() || !(hasClass(attrs, "lz-card") || hasClass(attrs, "lz-hero-slide"))) continue;
            Matcher title = CHAPTER_NAME.matcher(links.group(2));
            Matcher images = PAGE_IMAGE.matcher(links.group(2));
            String image = images.find() ? SiteIndex.attribute(images.group(1), "src") : "";
            addBook(books, href, title.find() ? SiteIndex.text(title.group(1)) : "", image);
        }
        result.books.addAll(books.values());
        return result;
    }

    private static void addBook(LinkedHashMap<String, SiteIndex.Entry> books, String path, String name, String image) {
        if (!name.trim().isEmpty() && COMIC.matcher(path).matches())
            books.putIfAbsent(ORIGIN + path, new SiteIndex.Entry(ORIGIN + path, name.trim(), 3, imageUrl(image, true)));
    }

    static String cover(String html) {
        return imageUrl(meta(html, "property", "og:image"), true);
    }

    private static String meta(String html, String key, String value) {
        Matcher tags = META.matcher(SiteIndex.safeHtml(html));
        while (tags.find()) {
            String attributes = tags.group(1);
            if (value.equals(SiteIndex.attribute(attributes, key))) return SiteIndex.attribute(attributes, "content");
        }
        return "";
    }

    private static boolean hasClass(String attributes, String name) {
        return Pattern.compile("(?:^|\\s)" + name + "(?:\\s|$)")
                .matcher(SiteIndex.attribute(attributes, "class")).find();
    }

    static final class Detail {
        final String title, summary;
        final LinkedHashMap<String, String> chapters;

        Detail(String title, String summary, LinkedHashMap<String, String> chapters) {
            this.title = title;
            this.summary = summary;
            this.chapters = chapters;
        }
    }

    static Detail detail(String html, String url) throws IOException {
        String safe = SiteIndex.safeHtml(html);
        Matcher title = TITLE.matcher(safe);
        String name = title.find() ? SiteIndex.text(title.group(1)) : "漫画";
        String expectedPath = "/chapter/" + URI.create(comicUrl(url)).getPath().substring("/comic/".length()) + "/";
        LinkedHashMap<String, String> chapters = new LinkedHashMap<>();
        // Match only chapter rows, including rows hidden behind the site's expand button.
        Matcher rows = CHAPTER_ITEM.matcher(safe);
        while (rows.find()) {
            if (!hasClass(rows.group(1), "chapter-item")) continue;
            Matcher link = LINK.matcher(rows.group(2));
            Matcher label = CHAPTER_NAME.matcher(rows.group(2));
            if (!link.find() || !label.find()) continue;
            String href = SiteIndex.attribute(link.group(1), "href");
            if (CHAPTER.matcher(href).matches() && href.startsWith(expectedPath))
                chapters.putIfAbsent(href, SiteIndex.text(label.group(1)));
        }
        if (chapters.isEmpty()) throw new IOException("KK 酷看漫画未返回公开章节目录");
        return new Detail(name, meta(safe, "name", "description"), chapters);
    }

    static List<String> images(String html) throws IOException {
        LinkedHashSet<String> images = new LinkedHashSet<>();
        Matcher pages = CHAPTER_ITEM.matcher(SiteIndex.safeHtml(html));
        while (pages.find()) {
            if (!hasClass(pages.group(1), "comic-page")) continue;
            Matcher image = PAGE_IMAGE.matcher(pages.group(2));
            if (!image.find()) continue;
            String address = imageUrl(SiteIndex.attribute(image.group(1), "src"), false);
            if (!address.isEmpty()) images.add(address);
        }
        if (images.isEmpty()) throw new IOException("KK 酷看漫画未提供公开章节图片");
        return new ArrayList<>(images);
    }
}
