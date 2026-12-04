package app.jingman.reader;
import java.util.*;

/** UI-owned search state that interleaves results and keeps source editions separate. */
public final class CombinedSearchResults {
    public final String query;
    private final LinkedHashMap<String,SiteIndex.Entry> qiman=new LinkedHashMap<>(),baozi=new LinkedHashMap<>(),kk=new LinkedHashMap<>();
    private final Set<String> loadedPages=new HashSet<>();
    public boolean qimanLoading=true,baoziLoading,kkLoading;
    public String qimanError="",baoziError="",kkError="",baoziNext,kkNext;
    public CombinedSearchResults(String query){this.query=query;baoziNext=BaoziSource.searchUrl(query);kkNext=KkSource.searchUrl(query);}
    public void setQiman(List<SiteIndex.Entry> entries){add(qiman,entries,SiteIndex.ORIGIN);qimanLoading=false;}
    private static void add(Map<String,SiteIndex.Entry> target,List<SiteIndex.Entry> entries,String origin){
        for(SiteIndex.Entry e:entries)try{String url=Sources.normalize(e.url);if(Sources.isComic(url)&&url.startsWith(origin+"/"))target.put(url,new SiteIndex.Entry(url,e.title,3,e.cover));}catch(IllegalArgumentException ignored){}
    }
    public void appendBaozi(String pageUrl,SiteIndex.Page page){
        int oldSize=baozi.size();boolean alreadyHadPage=loadedPages.stream().anyMatch(url->Sources.baozi(url));add(baozi,page.books,BaoziSource.ORIGIN);loadedPages.add(pageUrl);baoziLoading=false;baoziError="";
        String next=page.next;
        try{if(next!=null){next=BaoziSource.normalize(next);if(!java.net.URI.create(next).getPath().equals("/baozimhapp/search")||!BaoziSource.query(next,"q","").equals(query))next=null;}}catch(IllegalArgumentException e){next=null;}
        baoziNext=next!=null&&!loadedPages.contains(next)&&(!alreadyHadPage||baozi.size()>oldSize)?next:null;
    }
    public void appendKk(String pageUrl,SiteIndex.Page page){
        int oldSize=kk.size();
        add(kk,page.books,KkSource.ORIGIN);loadedPages.add(pageUrl);kkLoading=false;kkError="";
        String next=page.next;
        kkNext=next!=null&&KkSource.isUrl(next)&&SiteIndex.isSearch(next)
                &&SiteIndex.searchQuery(next).equals(query)&&!loadedPages.contains(next)&&kk.size()>oldSize?next:null;
    }
    public int qimanCount(){return qiman.size();}
    public int baoziCount(){return baozi.size();}
    public int kkCount(){return kk.size();}
    public List<SiteIndex.Entry> merged(){
        List<SiteIndex.Entry> result=new ArrayList<>();Iterator<SiteIndex.Entry> a=qiman.values().iterator(),b=baozi.values().iterator(),c=kk.values().iterator();
        while(a.hasNext()||b.hasNext()||c.hasNext()){if(a.hasNext())result.add(a.next());if(b.hasNext())result.add(b.next());if(c.hasNext())result.add(c.next());}return result;
    }
}
