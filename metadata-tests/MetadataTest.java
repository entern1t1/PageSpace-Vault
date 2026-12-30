package com.xz1.library;
import java.io.*;import java.util.zip.*;import java.nio.charset.StandardCharsets;
public class MetadataTest {
  static void eq(String wanted,String got){if(!wanted.equals(got))throw new AssertionError("expected "+wanted+" got "+got);}
  static void put(ZipOutputStream z,String n,String s)throws Exception{z.putNextEntry(new ZipEntry(n));z.write(s.getBytes(StandardCharsets.UTF_8));z.closeEntry();}
  static File epub(String metadata)throws Exception{File f=File.createTempFile("metadata-",".epub");try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){put(z,"META-INF/container.xml","<container xmlns='urn:oasis:names:tc:opendocument:xmlns:container'><rootfiles><rootfile full-path='content.opf'/></rootfiles></container>");put(z,"content.opf","<package xmlns='http://www.idpf.org/2007/opf' xmlns:dc='http://purl.org/dc/elements/1.1/' version='3.0'><metadata>"+metadata+"</metadata></package>");}return f;}
  static BookMetadata.Result inspect(String metadata)throws Exception{File f=epub(metadata);try{return BookMetadata.inspect(f,"test.epub");}finally{f.delete();}}
  public static void main(String[] args)throws Exception{
    BookMetadata.Result r=inspect("<dc:creator id='translator'>某译者</dc:creator><dc:creator id='author'>Albert Camus</dc:creator><meta refines='#translator' property='role'>trl</meta><meta refines='#author' property='role'>aut</meta><dc:language>zh</dc:language>");eq("加缪",r.author);eq("法国",r.country);
    r=inspect("<dc:creator>余华</dc:creator><dc:language>en</dc:language>");eq("余华",r.author);eq("中国",r.country);
    r=inspect("<dc:creator>Unverified Writer</dc:creator><dc:language>fr</dc:language><dc:coverage>France</dc:coverage>");eq("Unverified Writer",r.author);eq("待分类",r.country);
    r=inspect("<dc:creator id='only'>某译者</dc:creator><meta refines='#only' property='role'>trl</meta>");eq("未知作者",r.author);eq("待分类",r.country);
    r=BookMetadata.inspect(new File("missing.epub"),"战争与和平 - 列夫·托尔斯泰.epub");eq("托尔斯泰",r.author);eq("俄罗斯",r.country);
    r=BookMetadata.inspect(new File("missing.epub"),"abc.epub");eq("未知作者",r.author);eq("待分类",r.country);
    File pdf=File.createTempFile("metadata-",".pdf");try(FileOutputStream o=new FileOutputStream(pdf)){o.write("%PDF-1.4\n1 0 obj << /Author (Ernest Hemingway) >> endobj\ntrailer << /Info 1 0 R >>\n%%EOF".getBytes(StandardCharsets.US_ASCII));}r=BookMetadata.inspect(pdf,"test.pdf");pdf.delete();eq("海明威",r.author);eq("美国",r.country);
    if(BookMetadata.validSegment("../x")||BookMetadata.validSegment("a/b")||BookMetadata.validSegment("a\\b")||BookMetadata.validSegment("."))throw new AssertionError("dangerous segment accepted");
    eq("a b",BookMetadata.segment("a/b","unknown"));eq("俄国",BookMetadata.sameCountry("俄罗斯","俄国")?"俄国":"not");eq("same",BookMetadata.sameAuthor("Leo Tolstoy","列夫·托尔斯泰")?"same":"not");
    System.out.println("9 isolated metadata and safety tests passed.");
  }
}