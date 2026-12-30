package com.xz1.library;

import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import okhttp3.*;
import okio.BufferedSink;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

final class DavClient {
    static final HttpUrl ROOT = HttpUrl.get("https://stowdrive.com/dav/Books/");
    static final long LIMIT = 100_000_000L;
    static final MediaType XML = MediaType.get("application/xml; charset=utf-8");
    static final MediaType OCTETS = MediaType.get("application/octet-stream");
    private final OkHttpClient http = new OkHttpClient.Builder()
        .connectTimeout(20,TimeUnit.SECONDS).readTimeout(60,TimeUnit.SECONDS)
        .writeTimeout(120,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build();
    private final String auth;
    DavClient(String user,String password) { auth=Credentials.basic(user,password,StandardCharsets.UTF_8); }
    static class Item {
        final HttpUrl url; final boolean folder; final String name; final String etag;
        Item(HttpUrl u,boolean d,String n,String t){url=u;folder=d;name=n;etag=t;}
        boolean book(){String n=name.toLowerCase(Locale.ROOT);return !folder&&(n.endsWith(".epub")||n.endsWith(".pdf"));}
    }
    private static List<String> parts(HttpUrl u){
        List<String> x=new ArrayList<>(u.pathSegments());while(!x.isEmpty()&&x.get(x.size()-1).isEmpty())x.remove(x.size()-1);return x;
    }
    static boolean inside(HttpUrl u) {
        if(u==null||!u.scheme().equals("https")||!u.host().equals(ROOT.host())||u.port()!=ROOT.port()
          ||!u.username().isEmpty()||!u.password().isEmpty()||u.query()!=null||u.fragment()!=null)return false;
        List<String> rp=parts(ROOT),p=parts(u);
        if(p.size()<rp.size()||!p.subList(0,rp.size()).equals(rp))return false;
        for(String s:p)if(s.isEmpty()||s.equals("..")||s.equals(".")||s.contains("/")||s.contains("\\"))return false;
        return true;
    }
    static boolean samePath(HttpUrl a,HttpUrl b){return inside(a)&&inside(b)&&parts(a).equals(parts(b));}
    static HttpUrl parent(HttpUrl current){
        if(!inside(current)||samePath(current,ROOT))return ROOT;
        List<String> p=parts(current);HttpUrl.Builder b=ROOT.newBuilder();
        for(int i=parts(ROOT).size();i<p.size()-1;i++)b.addPathSegment(p.get(i));
        if(!b.build().encodedPath().endsWith("/"))b.addPathSegment("");
        return b.build();
    }
    static HttpUrl child(HttpUrl current,String name,boolean folder){
        if(!inside(current)||name==null||name.matches("(?s).*\\p{Cntrl}.*")||name.trim().isEmpty()||name.equals(".")||name.equals("..")||name.contains("/")||name.contains("\\"))throw new IllegalArgumentException("名称无效");
        HttpUrl.Builder b=current.newBuilder().addPathSegment(name);if(folder)b.addPathSegment("");return b.build();
    }
    private Request.Builder request(HttpUrl url){
        if(!inside(url))throw new IllegalArgumentException("路径不在 Books 内");
        return new Request.Builder().url(url).header("Authorization",auth);
    }
    private static void ok(Response r) throws IOException{
        if(!r.isSuccessful())throw new HttpStatusException(r.code());
    }
    List<Item> list(HttpUrl folder) throws Exception {
        String xml="<?xml version=\"1.0\" encoding=\"utf-8\"?><d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/><d:getetag/></d:prop></d:propfind>";
        Request req=request(folder).header("Depth","1").method("PROPFIND",RequestBody.create(xml,XML)).build();
        try(Response r=http.newCall(req).execute()){
            ok(r);if(r.body()==null)throw new IOException("空响应");
            XmlPullParser p=Xml.newPullParser();
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
            p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
            p.setInput(r.body().byteStream(),null);
            List<Item> items=new ArrayList<>();String href=null,etag=null;boolean collection=false,inResponse=false,resourceType=false;
            for(int e=p.getEventType();e!=XmlPullParser.END_DOCUMENT;e=p.next()){
                if(e==XmlPullParser.START_TAG && "DAV:".equals(p.getNamespace())){
                    switch(p.getName()){
                        case "response":inResponse=true;href=null;etag=null;collection=false;resourceType=false;break;
                        case "href":if(inResponse&&href==null)href=p.nextText();break;
                        case "resourcetype":if(inResponse)resourceType=true;break;
                        case "collection":if(inResponse)collection=true;break;
                        case "getetag":if(inResponse)etag=p.nextText();break;
                    }
                }else if(e==XmlPullParser.END_TAG&&"DAV:".equals(p.getNamespace())&&"response".equals(p.getName())){
                    inResponse=false;if(href==null)continue;HttpUrl u=folder.resolve(href.trim());
                    if(!inside(u)||samePath(u,folder))continue;
                    List<String> fp=parts(folder),up=parts(u);
                    if(up.size()!=fp.size()+1||!up.subList(0,fp.size()).equals(fp))continue;
                    collection=collection||u.encodedPath().endsWith("/");
                    if(!collection&&!resourceType)continue;
                    if(collection&&!u.encodedPath().endsWith("/"))u=u.newBuilder().addPathSegment("").build();
                    String n=up.get(up.size()-1);Item item=new Item(u,collection,n,etag);
                    if(item.folder||item.book())items.add(item);
                }
            }
            items.sort(Comparator.comparing((Item i)->!i.folder).thenComparing(i->i.name,String.CASE_INSENSITIVE_ORDER));
            return items;
        }
    }
    void delete(Item i)throws Exception{
        if(!inside(i.url)||!i.book()||i.url.encodedPath().endsWith("/")||samePath(i.url,ROOT))throw new IOException("只能删除 Books 中单本 EPUB/PDF");
        Request.Builder b=request(i.url).delete();if(i.etag!=null&&!i.etag.trim().isEmpty())b.header("If-Match",i.etag.trim());
        try(Response r=http.newCall(b.build()).execute()){ok(r);}
    }
    void download(Item i,OutputStream output)throws Exception{
        if(!i.book()||!inside(i.url))throw new IOException("非法书籍路径");
        try(Response r=http.newCall(request(i.url).get().build()).execute()){
            ok(r);if(r.body()==null)throw new IOException("无下载内容");
            try(InputStream in=r.body().byteStream()){byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)output.write(buf,0,n);}
        }
    }
    static final class HttpStatusException extends IOException{final int status;HttpStatusException(int status){super("WebDAV 请求失败 HTTP "+status);this.status=status;}}
    static final class Destination{
        final String country,author,note;
        Destination(String c,String a,String n){country=c;author=a;note=n;}
    }
    private static boolean equalSegment(String a,String b){return java.text.Normalizer.normalize(a,java.text.Normalizer.Form.NFC).equalsIgnoreCase(java.text.Normalizer.normalize(b,java.text.Normalizer.Form.NFC));}
    private Item existingFolder(List<Item> rows,String name)throws IOException{
        for(Item i:rows)if(equalSegment(i.name,name)){if(!i.folder)throw new IOException("同名文件占用了目录名称："+name);return i;}return null;
    }
    /** Find existing aliases without assuming book language is nationality. Never changes cloud. */
    Destination suggest(BookMetadata.Result guess)throws Exception{
        List<Item> roots=list(ROOT);List<Item> matching=new ArrayList<>();String c=guess.country,a=guess.author;
        if(!BookMetadata.UNKNOWN_COUNTRY.equals(c)){
            for(Item i:roots)if(i.folder&&BookMetadata.sameCountry(i.name,c))matching.add(i);
            matching.sort(Comparator.comparing((Item i)->!equalSegment(i.name,c)));
        }else if(!BookMetadata.UNKNOWN_AUTHOR.equals(a)){
            for(Item i:roots)if(i.folder&&!BookMetadata.UNKNOWN_COUNTRY.equals(i.name))matching.add(i);
        }
        if(BookMetadata.UNKNOWN_AUTHOR.equals(a)){for(Item country:matching)return new Destination(country.name,a,"沿用已有国家目录；作者待确认");return new Destination(c,a,"未找到对应作者目录");}
        Item foundCountry=null,foundAuthor=null;boolean ambiguous=false;int inspected=0;boolean unknown=BookMetadata.UNKNOWN_COUNTRY.equals(c);
        for(Item country:matching){
            if(Thread.currentThread().isInterrupted())throw new IOException("已取消");
            if(++inspected>24)break;
            for(Item writer:list(country.url))if(writer.folder&&BookMetadata.sameAuthor(writer.name,a)){
                if(foundAuthor!=null&&!samePath(foundAuthor.url,writer.url)){ambiguous=true;continue;}
                foundCountry=country;foundAuthor=writer;
            }
            if(!unknown&&foundAuthor!=null)break;
        }
        if(foundAuthor!=null&&!ambiguous)return new Destination(foundCountry.name,foundAuthor.name,unknown?"按现有作者目录建议；国籍未验证":"沿用现有国家和作者目录");
        if(ambiguous)return new Destination(c,a,"多个现有作者目录匹配，请确认");
        if(!unknown&&!matching.isEmpty())return new Destination(matching.get(0).name,a,"沿用已有国家目录；作者目录将在上传时检查");
        return new Destination(c,a,inspected>24?"只检查前 24 个国家目录，请确认路径":"未找到现有作者目录；将检查并创建所需目录");
    }
    /** Only create exact validated path components under Books, then confirm by listing. */
    HttpUrl ensureFolder(HttpUrl parent,String name)throws Exception{
        if(!BookMetadata.validSegment(name)||!inside(parent))throw new IOException("分类目录名称无效");
        Item existing=existingFolder(list(parent),name);if(existing!=null)return existing.url;
        try{mkdir(parent,name);}catch(HttpStatusException e){
            if(e.status!=405&&e.status!=409)throw e;
            existing=existingFolder(list(parent),name);if(existing==null)throw new IOException("无法确认云端目录已存在（HTTP "+e.status+"）");return existing.url;
        }
        existing=existingFolder(list(parent),name);if(existing==null)throw new IOException("目录已请求创建，但尚未确认存在，请稍后重试");return existing.url;
    }
    HttpUrl classificationFolder(String country,String author)throws Exception{
        if(!BookMetadata.validSegment(country)||!BookMetadata.validSegment(author))throw new IOException("国家或作者目录名称无效");
        HttpUrl countryFolder=ensureFolder(ROOT,country);return ensureFolder(countryFolder,author);
    }    void mkdir(HttpUrl folder,String name)throws Exception{
        HttpUrl u=child(folder,name,true);
        try(Response r=http.newCall(request(u).method("MKCOL",null).build()).execute()){ok(r);}
    }
    void upload(HttpUrl folder,String name,File local)throws Exception{
        if(local.length()<=0||local.length()>LIMIT)throw new IOException("超过100 MB 或文件为空");
        HttpUrl u=child(folder,name,false);
        Item item=new Item(u,false,name,null);
        if(!item.book())throw new IOException("只支持 EPUB/PDF");
        for(Item e:list(folder))if(samePath(e.url,u))throw new IOException("同名文件已存在，未覆盖。");
        Request rq=request(u).header("If-None-Match","*").put(RequestBody.create(local,OCTETS)).build();
        try(Response r=http.newCall(rq).execute()){ok(r);}
    }
}
