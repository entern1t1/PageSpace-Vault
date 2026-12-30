package com.xz1.library;
import android.content.*;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
final class CredentialsStore {
 static final String ALIAS="xz1-controller-webdav";
 static final String PREF="dav";
 static final class Saved {
  final String url,user,password;
  Saved(String u,String n,String p){url=u;user=n;password=p;}
 }
 static javax.crypto.SecretKey key(boolean create)throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(!ks.containsAlias(ALIAS)){if(!create)throw new GeneralSecurityException("本机密钥已丢失，请重新输入一次密码");KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());kg.generateKey();}
  return (javax.crypto.SecretKey)ks.getKey(ALIAS,null);
 }
 static boolean hasSaved(Context c){SharedPreferences p=c.getSharedPreferences(PREF,0);return p.contains("v2Cipher")||p.contains("cipher");}
 static synchronized void save(Context c,String url,String user,String password)throws Exception{
  if(url.isEmpty()||user.isEmpty()||password.isEmpty())throw new IllegalArgumentException("登录信息不完整");
  Cipher ci=Cipher.getInstance("AES/GCM/NoPadding");ci.init(Cipher.ENCRYPT_MODE,key(true));
  byte[] payload=new JSONObject().put("url",url).put("user",user).put("password",password).toString().getBytes(StandardCharsets.UTF_8);
  byte[] data=ci.doFinal(payload);
  if(!c.getSharedPreferences(PREF,0).edit().putString("v2Iv",Base64.encodeToString(ci.getIV(),Base64.NO_WRAP)).putString("v2Cipher",Base64.encodeToString(data,Base64.NO_WRAP)).remove("url").remove("user").remove("iv").remove("cipher").commit())throw new java.io.IOException("设备保存登录失败，请重试");
 }
 private static String decrypt(SharedPreferences p,String iv,String data)throws Exception{
  Cipher ci=Cipher.getInstance("AES/GCM/NoPadding");ci.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(p.getString(iv,""),Base64.NO_WRAP)));
  return new String(ci.doFinal(Base64.decode(p.getString(data,""),Base64.NO_WRAP)),StandardCharsets.UTF_8);
 }
 static synchronized Saved read(Context c)throws Exception{
  SharedPreferences p=c.getSharedPreferences(PREF,0);
  if(p.contains("v2Cipher")){JSONObject o=new JSONObject(decrypt(p,"v2Iv","v2Cipher"));return new Saved(o.getString("url"),o.getString("user"),o.getString("password"));}
  if(!p.contains("cipher"))return null;
  String url=p.getString("url",""),user=p.getString("user","");String pass=decrypt(p,"iv","cipher");
  if(url.isEmpty()||user.isEmpty()||pass.isEmpty())throw new GeneralSecurityException("旧登录信息不完整");
  Saved legacy=new Saved(url,user,pass);
  // Migration is best effort. Old encrypted credentials remain usable if re-encryption fails.
  try{save(c,url,user,pass);}catch(Exception ignored){}
  return legacy;
 }
 static DavClient load(Context c)throws Exception{
  Saved s=read(c);if(s==null)return null;
  if(!DavClient.ROOT.toString().equals(s.url))throw new GeneralSecurityException("已保存地址与当前服务不符");
  return new DavClient(s.user,s.password);
 }
 static synchronized void clear(Context c)throws Exception{
  if(!c.getSharedPreferences(PREF,0).edit().clear().commit())throw new java.io.IOException("无法清除保存的登录，请重试");
 }
 interface Verification<T>{T run()throws Exception;}
 static <T>T verifyAndSave(Context c,String url,String user,String secret,Verification<T> verify)throws Exception{T rows=verify.run();save(c,url,user,secret);return rows;}
 static String resolvePassword(Saved s,String url,String user,String typed){
  if(!typed.isEmpty())return typed;
  if(s!=null&&url.equals(s.url)&&user.equals(s.user))return s.password;
  return "";
 }
}
