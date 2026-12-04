package app.jingman.reader;

/** Source selection and URL policy shared by navigation, covers and readers. */
public final class Sources {
    public static boolean baozi(String url){return BaoziSource.isUrl(url);}
    public static String normalize(String input){String value=input.trim();if(KkSource.isUrl(value))return KkSource.normalize(value);return BaoziSource.isUrl(value)||value.matches("^(?:(?:www|app|appcn)\\.)?baozimh\\.com(?:[/?#].*)?$")?BaoziSource.normalize(value):SiteIndex.normalize(value);}
    public static boolean isComic(String url){if(KkSource.isUrl(url))return KkSource.isComic(url);return baozi(url)?BaoziSource.isComic(url):SiteIndex.isComic(url);}
    public static String name(String url){return KkSource.isUrl(url)?KkSource.NAME:baozi(url)?"包子漫画":"奇漫屋";}
    public static String home(String url){return KkSource.isUrl(url)?KkSource.HOME:baozi(url)?BaoziSource.HOME:SiteIndex.ORIGIN+"/";}
    public static String category(String url){return KkSource.isUrl(url)?KkSource.CATEGORY:baozi(url)?BaoziSource.ORIGIN+"/baozimhapp/classify":SiteIndex.ORIGIN+"/category";}
    static String search(String url,String query){return KkSource.isUrl(url)?KkSource.searchUrl(query):baozi(url)?BaoziSource.searchUrl(query):SiteIndex.searchUrl(query);}
    public static SiteIndex.Page parse(String html,String url){return baozi(url)?BaoziSource.parse(html,url):SiteIndex.parse(html,url);}
    public static String detailCover(String html,String url){if(KkSource.isUrl(url))return KkSource.cover(html);return baozi(url)?BaoziSource.cover(html):SiteIndex.detailCover(html,url);}
    public static String coverUrl(String address,String base){String image=KkSource.imageUrl(address,true);if(!image.isEmpty())return image;image=BaoziSource.imageUrl(address,true);return image.isEmpty()?SiteIndex.coverUrl(address,base):image;}
}
