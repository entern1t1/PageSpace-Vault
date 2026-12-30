package com.xz1.library;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Offline bibliographic suggestions. Country describes author, never the book language. */
final class BookMetadata {
    static final String UNKNOWN_AUTHOR="未知作者",UNKNOWN_COUNTRY="待分类";
    static final int XML_LIMIT=2*1024*1024,PDF_LIMIT=2*1024*1024;
    static final class Result {
        final String author,country,authorSource,countrySource;
        Result(String a,String c,String as,String cs){author=a;country=c;authorSource=as;countrySource=cs;}
    }
    static final class Author {
        final String preferred,country;
        Author(String p,String c){preferred=p;country=c;}
    }
    private static final Map<String,Author> AUTHORS=new HashMap<>();
    private static final Map<String,String> COUNTRIES=new HashMap<>();
    static {
        country("中国","中","China","PRC","中国大陆");country("俄罗斯","俄","俄国","Russian Federation","Russia","俄罗斯帝国");
        country("法国","法","France");country("英国","英","UK","United Kingdom","Great Britain");country("美国","美","USA","US","United States","United States of America");
        country("日本","日","Japan");country("德国","德","Germany");country("奥地利","奥","Austria");country("意大利","意","Italy");country("西班牙","西","Spain");
        country("加拿大","加","Canada");country("哥伦比亚","Colombia");country("阿根廷","Argentina");country("智利","Chile");country("葡萄牙","Portugal");
        country("挪威","Norway");country("丹麦","Denmark");country("印度","India");country("哈萨克斯坦","哈国","Kazakhstan");country("爱尔兰","Ireland");
        author("中国","鲁迅","周树人","Lu Xun");author("中国","余华","Yu Hua");author("中国","格非","Ge Fei");author("中国","莫言","Mo Yan");author("中国","老舍","舒庆春","Lao She");author("中国","王小波","Wang Xiaobo");author("中国","路遥","Lu Yao");author("中国","沈从文","Shen Congwen");author("中国","曹雪芹","Cao Xueqin");author("中国","刘慈欣","Liu Cixin");author("中国","巴金","Ba Jin");author("中国","钱钟书","Qian Zhongshu");author("中国","王安忆","Wang Anyi");author("中国","苏童","Su Tong");author("中国","贾平凹","Jia Pingwa");author("中国","迟子建","Chi Zijian");
        author("俄罗斯","托尔斯泰","列夫·托尔斯泰","列夫·尼古拉耶维奇·托尔斯泰","Leo Tolstoy","Lev Tolstoy","Лев Толстой","Лев Николаевич Толстой");author("俄罗斯","陀思妥耶夫斯基","费奥多尔·陀思妥耶夫斯基","费奥多尔·米哈伊洛维奇·陀思妥耶夫斯基","Fyodor Dostoevsky","Fedor Dostoevsky","Dostoyevsky","Фёдор Достоевский","Федор Достоевский");author("俄罗斯","契诃夫","安东·契诃夫","Anton Chekhov","Антон Чехов");author("俄罗斯","普希金","亚历山大·普希金","Alexander Pushkin","Александр Пушкин");author("俄罗斯","屠格涅夫","伊凡·屠格涅夫","Ivan Turgenev");author("俄罗斯","高尔基","马克西姆·高尔基","Maxim Gorky");
        author("法国","加缪","阿尔贝·加缪","Albert Camus");author("法国","萨特","让-保罗·萨特","Jean-Paul Sartre");author("法国","雨果","维克多·雨果","Victor Hugo");author("法国","巴尔扎克","奥诺雷·德·巴尔扎克","Honoré de Balzac","Honore de Balzac");author("法国","福楼拜","居斯塔夫·福楼拜","Gustave Flaubert");author("法国","莫泊桑","居伊·德·莫泊桑","Guy de Maupassant");author("法国","大仲马","亚历山大·仲马","Alexandre Dumas");author("法国","小仲马","Alexandre Dumas fils");author("法国","司汤达","Stendhal");author("法国","左拉","Émile Zola","Emile Zola");
        author("英国","莎士比亚","威廉·莎士比亚","William Shakespeare");author("英国","狄更斯","查尔斯·狄更斯","Charles Dickens");author("英国","乔治·奥威尔","奥威尔","George Orwell");author("英国","简·奥斯汀","Jane Austen");author("英国","弗吉尼亚·伍尔夫","伍尔夫","Virginia Woolf");author("英国","阿加莎·克里斯蒂","Agatha Christie");author("英国","托尔金","J.R.R. Tolkien","J R R Tolkien");author("英国","毛姆","威廉·萨默塞特·毛姆","W. Somerset Maugham","Somerset Maugham");
        author("美国","海明威","欧内斯特·海明威","Ernest Hemingway");author("美国","马克·吐温","Mark Twain");author("美国","菲茨杰拉德","F. Scott Fitzgerald","Francis Scott Fitzgerald");author("美国","斯坦贝克","约翰·斯坦贝克","John Steinbeck");author("美国","爱伦·坡","埃德加·爱伦·坡","Edgar Allan Poe");author("美国","杰克·伦敦","Jack London");author("美国","福克纳","威廉·福克纳","William Faulkner");
        author("日本","夏目漱石","Natsume Soseki","Natsume Sōseki");author("日本","太宰治","Dazai Osamu","Osamu Dazai");author("日本","芥川龙之介","Ryunosuke Akutagawa","Akutagawa Ryūnosuke");author("日本","川端康成","Yasunari Kawabata");author("日本","三岛由纪夫","Yukio Mishima");author("日本","村上春树","村上春樹","Haruki Murakami");author("日本","东野圭吾","東野圭吾","Keigo Higashino");
        author("德国","歌德","约翰·沃尔夫冈·冯·歌德","Johann Wolfgang von Goethe");author("德国","席勒","Friedrich Schiller");author("德国","托马斯·曼","Thomas Mann");author("奥地利","茨威格","斯蒂芬·茨威格","Stefan Zweig");author("奥地利","弗洛伊德","西格蒙德·弗洛伊德","Sigmund Freud");
        author("意大利","但丁","Dante Alighieri");author("意大利","卡尔维诺","伊塔洛·卡尔维诺","Italo Calvino");author("西班牙","塞万提斯","Miguel de Cervantes");author("加拿大","玛格丽特·阿特伍德","Margaret Atwood");author("哥伦比亚","马尔克斯","加西亚·马尔克斯","Gabriel García Márquez","Gabriel Garcia Marquez");author("阿根廷","博尔赫斯","豪尔赫·路易斯·博尔赫斯","Jorge Luis Borges");author("智利","聂鲁达","巴勃罗·聂鲁达","Pablo Neruda");author("葡萄牙","萨拉马戈","José Saramago","Jose Saramago");author("挪威","易卜生","Henrik Ibsen");author("丹麦","安徒生","Hans Christian Andersen");author("印度","泰戈尔","Rabindranath Tagore");author("哈萨克斯坦","阿拜·库南巴耶夫","阿拜","Абай Құнанбайұлы","Abai Qunanbaiuly");author("爱尔兰","詹姆斯·乔伊斯","James Joyce");
    }
    private static void country(String main,String...aliases){COUNTRIES.put(normalize(main),main);for(String a:aliases)COUNTRIES.put(normalize(a),main);}
    private static void author(String c,String p,String...aliases){Author a=new Author(p,c);AUTHORS.put(normalize(p),a);for(String alias:aliases)AUTHORS.put(normalize(alias),a);}
    static String normalize(String input){return input==null?"":Normalizer.normalize(input,Normalizer.Form.NFKD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
    static String canonicalCountry(String input){String c=COUNTRIES.get(normalize(input));return c==null?input:c;}
    static String countryOf(String input){Author a=AUTHORS.get(normalize(input));return a==null?UNKNOWN_COUNTRY:a.country;}
    static boolean sameAuthor(String a,String b){
        String x=normalize(a),y=normalize(b);if(x.isEmpty()||y.isEmpty())return false;if(x.equals(y))return true;
        Author p=AUTHORS.get(x),q=AUTHORS.get(y);return p!=null&&p==q;
    }
    static boolean sameCountry(String a,String b){return a!=null&&b!=null&&normalize(canonicalCountry(a)).equals(normalize(canonicalCountry(b)));}
    static String preferredAuthor(String raw){Author a=AUTHORS.get(normalize(raw));return a==null?raw:a.preferred;}
    static String segment(String raw,String fallback){
        if(raw==null)return fallback;String s=raw.replaceAll("[/\\\\\\p{Cntrl}]+"," ").trim().replaceAll("\\s+"," ");
        if(s.length()>100)s=s.substring(0,100).trim();return validSegment(s)?s:fallback;
    }
    static boolean validSegment(String raw){return raw!=null&&!raw.trim().isEmpty()&&raw.length()<=120&&!raw.equals(".")&&!raw.equals("..")&&!raw.matches("(?s).*[/\\\\\\p{Cntrl}].*");}

    private static class Found{String raw,source;Found(String a,String s){raw=a;source=s;}}
    static Result inspect(File file,String fileName){
        Found found=null;
        try{String lower=fileName.toLowerCase(Locale.ROOT);if(lower.endsWith(".epub"))found=epub(file);else if(lower.endsWith(".pdf"))found=pdf(file);}catch(Exception ignored){}
        if(found==null||found.raw==null||found.raw.trim().isEmpty())found=filename(fileName);
        if(found==null)return new Result(UNKNOWN_AUTHOR,UNKNOWN_COUNTRY,"未识别到作者","国籍未知，请确认");
        String raw=found.raw.trim(),country=UNKNOWN_COUNTRY,why="国籍未知，请确认";
        Matcher bracket=Pattern.compile("^[\\[【（(]([^\\]】）)]+)[\\]】）)]\\s*(.+)$").matcher(raw);
        if(bracket.matches()){
            String known=COUNTRIES.get(normalize(bracket.group(1)));
            if(known!=null){country=known;why="书籍或文件名标注（待确认）";raw=bracket.group(2).trim();}
        }
        Author known=AUTHORS.get(normalize(raw));if(known!=null){if(country.equals(UNKNOWN_COUNTRY)){country=known.country;why="内置作者国籍表（待确认）";}else if(!country.equals(known.country)){country=UNKNOWN_COUNTRY;why="标注与内置作者国籍不一致，请确认";}raw=known.preferred;}
        return new Result(segment(raw,UNKNOWN_AUTHOR),country,found.source,why);
    }
    private static Found filename(String name){
        String base=name.replaceFirst("(?i)\\.(epub|pdf)$","").trim();
        Matcher explicit=Pattern.compile("(?:作者|著者|author)\\s*[:：]\\s*([^;；|｜]+)",Pattern.CASE_INSENSITIVE).matcher(base);
        if(explicit.find()){String candidate=explicit.group(1).trim();if(validSegment(candidate))return new Found(candidate,"文件名作者标注（待确认）");}
        for(String part:base.split("\\s+[-–—]\\s+|\\s*[|｜_]+\\s*")){
            String token=part.trim();Matcher m=Pattern.compile("^[\\[【（(]([^\\]】）)]+)[\\]】）)]\\s*(.+)$").matcher(token);
            String check=m.matches()?m.group(2):token;
            if(AUTHORS.containsKey(normalize(check)))return new Found(token,"文件名匹配内置作者（待确认）");
        }
        return null;
    }
    private static byte[] bytes(InputStream in,int limit)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int r;
        while((r=in.read(b))!=-1){if(out.size()+r>limit)throw new IOException("元数据过大");out.write(b,0,r);}return out.toByteArray();
    }
    private static void xml(byte[] data,DefaultHandler handler)throws Exception{
        String check=new String(data,StandardCharsets.ISO_8859_1).replace("\0","").toUpperCase(Locale.ROOT);
        if(check.contains("<!DOCTYPE")||check.contains("<!ENTITY"))throw new IOException("不解析外部声明");
        SAXParserFactory factory=SAXParserFactory.newInstance();factory.setNamespaceAware(true);
        for(String f:new String[]{"http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities","http://apache.org/xml/features/nonvalidating/load-external-dtd"})try{factory.setFeature(f,false);}catch(Exception ignored){}
        try{factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);}catch(Exception ignored){}
        XMLReader reader=factory.newSAXParser().getXMLReader();reader.setEntityResolver((a,b)->{throw new SAXException("禁止外部实体");});reader.setContentHandler(handler);reader.parse(new InputSource(new ByteArrayInputStream(data)));
    }
    private static String local(String l,String q){return l==null||l.isEmpty()?q.substring(q.lastIndexOf(':')+1):l;}
    private static String attr(Attributes a,String key){for(int i=0;i<a.getLength();i++)if(local(a.getLocalName(i),a.getQName(i)).equals(key))return a.getValue(i);return "";}
    private static Found epub(File file)throws Exception{
        try(ZipFile z=new ZipFile(file)){
            if(z.size()>20000)throw new IOException("EPUB 条目过多");
            ZipEntry container=z.getEntry("META-INF/container.xml");if(container==null)return null;
            String[] path={null};try(InputStream in=z.getInputStream(container)){xml(bytes(in,XML_LIMIT),new DefaultHandler(){
                @Override public void startElement(String uri,String l,String q,Attributes a){if(path[0]==null&&"rootfile".equals(local(l,q)))path[0]=attr(a,"full-path");}
            });}
            if(path[0]==null||path[0].isEmpty()||path[0].startsWith("/")||path[0].contains("\\")||Arrays.asList(path[0].split("/")).contains(".."))return null;
            ZipEntry opf=z.getEntry(path[0]);if(opf==null||opf.isDirectory())return null;
            class Creator{String id,role,name="";Creator(String i,String r){id=i;role=r;}}
            List<Creator> creators=new ArrayList<>();Map<String,String> refined=new HashMap<>();
            try(InputStream in=z.getInputStream(opf)){xml(bytes(in,XML_LIMIT),new DefaultHandler(){
                int depth=0,captureDepth=-1;Creator c;String ref;StringBuilder buf;
                @Override public void startElement(String uri,String l,String q,Attributes a)throws SAXException{
                    if(++depth>96)throw new SAXException("元数据层级过深");String tag=local(l,q);
                    if(captureDepth<0&&"creator".equals(tag)&&"http://purl.org/dc/elements/1.1/".equals(uri)&&creators.size()<32){c=new Creator(attr(a,"id"),attr(a,"role"));buf=new StringBuilder();captureDepth=depth;ref=null;}
                    else if(captureDepth<0&&"meta".equals(tag)&&"role".equals(attr(a,"property"))&&attr(a,"refines").startsWith("#")){ref=attr(a,"refines").substring(1);buf=new StringBuilder();captureDepth=depth;c=null;}
                }
                @Override public void characters(char[] b,int start,int len){if(buf!=null&&buf.length()<2000)buf.append(b,start,Math.min(len,2000-buf.length()));}
                @Override public void endElement(String u,String l,String q){if(depth==captureDepth){String v=buf.toString().trim();if(c!=null&&!v.isEmpty()){c.name=v;creators.add(c);}else if(ref!=null&&!v.isEmpty())refined.put(ref,v);captureDepth=-1;buf=null;c=null;ref=null;}depth--;}
            });}
            Creator unknown=null;for(Creator c:creators){String role=refined.getOrDefault(c.id,c.role).trim().toLowerCase(Locale.ROOT);if(role.equals("aut")||role.endsWith(":aut")||role.equals("author")||role.endsWith("/aut"))return new Found(c.name,"EPUB 作者元数据"+(creators.size()>1?"（多位贡献者，优先作者角色）":""));if(role.isEmpty()&&unknown==null)unknown=c;}
            return unknown==null?null:new Found(unknown.name,"EPUB creator 元数据（待确认"+(creators.size()>1?"，多位贡献者":"")+"）");
        }
    }
    private static Found pdf(File file)throws Exception{
        String head,tail;try(RandomAccessFile in=new RandomAccessFile(file,"r")){int n=(int)Math.min(PDF_LIMIT,in.length());byte[] b=new byte[n];in.readFully(b);head=new String(b,StandardCharsets.ISO_8859_1);in.seek(Math.max(0,in.length()-PDF_LIMIT));b=new byte[(int)Math.min(PDF_LIMIT,in.length())];in.readFully(b);tail=new String(b,StandardCharsets.ISO_8859_1);}
        if(!head.startsWith("%PDF-")||Pattern.compile("/Encrypt\\s+\\d+\\s+\\d+\\s+R").matcher(tail).find())return null;
        Matcher info=Pattern.compile("/Info\\s+(\\d+)\\s+(\\d+)\\s+R").matcher(tail);String id=null,gen=null;while(info.find()){id=info.group(1);gen=info.group(2);}if(id==null)return null;
        Pattern obj=Pattern.compile("(?s)(?:^|\\s)"+Pattern.quote(id)+"\\s+"+Pattern.quote(gen)+"\\s+obj\\b(.*?)\\bendobj\\b");
        String body=null;for(String s:new String[]{tail,head}){Matcher o=obj.matcher(s);if(o.find()){body=o.group(1);break;}}if(body==null||body.length()>65536)return null;
        Matcher author=Pattern.compile("/Author\\s*(?=[(<])").matcher(body);if(!author.find())return null;int i=author.end();ByteArrayOutputStream out=new ByteArrayOutputStream();
        if(body.charAt(i)=='('){int level=1;for(i++;i<body.length()&&out.size()<4096;i++){char c=body.charAt(i);if(c=='\\'&&++i<body.length()){c=body.charAt(i);if(c=='n')out.write('\n');else if(c=='r')out.write('\r');else if(c=='t')out.write('\t');else if(c=='b')out.write('\b');else if(c=='f')out.write('\f');else if(c=='\n'){}else if(c=='\r'){if(i+1<body.length()&&body.charAt(i+1)=='\n')i++;}else if(c>='0'&&c<='7'){int v=c-'0';for(int k=0;k<2&&i+1<body.length()&&body.charAt(i+1)>='0'&&body.charAt(i+1)<='7';k++)v=v*8+body.charAt(++i)-'0';out.write(v);}else out.write(c);}else if(c=='('){level++;out.write(c);}else if(c==')'){if(--level==0)break;out.write(c);}else out.write(c);}if(level!=0)return null;
        }else{int e=body.indexOf('>',i+1);if(e<0||e-i>8192)return null;String hex=body.substring(i+1,e).replaceAll("\\s+","");if(!hex.matches("[0-9A-Fa-f]+"))return null;if((hex.length()&1)==1)hex+="0";for(int k=0;k<hex.length();k+=2)out.write(Integer.parseInt(hex.substring(k,k+2),16));}
        byte[] b=out.toByteArray();String decoded;
        if(b.length>=2&&(b[0]&255)==254&&(b[1]&255)==255)decoded=new String(b,2,b.length-2,StandardCharsets.UTF_16BE);
        else if(b.length>=2&&(b[0]&255)==255&&(b[1]&255)==254)decoded=new String(b,2,b.length-2,StandardCharsets.UTF_16LE);
        else {boolean ascii=true;for(byte x:b)if((x&128)!=0){ascii=false;break;}if(ascii)decoded=new String(b,StandardCharsets.US_ASCII);else decoded=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();}
        decoded=decoded.trim();return decoded.isEmpty()?null:new Found(decoded,"PDF 文件作者元数据（待确认）");
    }
}