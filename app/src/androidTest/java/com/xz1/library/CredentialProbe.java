package com.xz1.library;
import android.app.Instrumentation;
import android.app.Activity;
import android.os.Bundle;
import android.content.*;
import android.util.Base64;
import android.security.keystore.*;
import java.security.*;
import javax.crypto.*;
import java.nio.charset.StandardCharsets;
/** Run on disposable test emulator only: no cloud requests. */
public class CredentialProbe extends Instrumentation {
 Bundle args;int checks;
 static final String EMAIL="test@example.invalid",SECRET="Synthetic-password-2981";
 void check(boolean b){if(!b)throw new AssertionError("check "+checks);checks++;}
 @Override public void onCreate(Bundle b){args=b;super.onCreate(b);start();}
 @Override public void onStart(){
  Bundle report=new Bundle();
  try{
   Context c=getTargetContext();String phase=args.getString("phase","seed");
   SharedPreferences p=c.getSharedPreferences("dav",0);
   if(phase.equals("seed")){
    if(p.contains("cipher")||p.contains("v2Cipher"))throw new AssertionError("Use clean disposable emulator; no existing credential should exist");
    KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");kg.init(new KeyGenParameterSpec.Builder("xz1-controller-webdav",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());Cipher ci=Cipher.getInstance("AES/GCM/NoPadding");ci.init(Cipher.ENCRYPT_MODE,kg.generateKey());
    byte[] bytes=ci.doFinal(SECRET.getBytes(StandardCharsets.UTF_8));
    check(p.edit().putString("url",DavClient.ROOT.toString()).putString("user",EMAIL).putString("iv",Base64.encodeToString(ci.getIV(),Base64.NO_WRAP)).putString("cipher",Base64.encodeToString(bytes,Base64.NO_WRAP)).commit());
   }else if(phase.equals("migrate")){
    CredentialsStore.Saved s=CredentialsStore.read(c);check(s.user.equals(EMAIL)&&s.password.equals(SECRET));
    check(p.contains("v2Cipher")&&!p.contains("user")&&!p.contains("cipher")&&!p.contains("url"));
    check(!p.getAll().toString().contains(SECRET)&&!p.getAll().toString().contains(EMAIL));
    check(CredentialsStore.load(c)!=null); // constructs client, no network calls
   }else if(phase.equals("persist")){
    CredentialsStore.Saved s=CredentialsStore.read(c);check(s.user.equals(EMAIL)&&s.password.equals(SECRET));
    check(CredentialsStore.resolvePassword(s,DavClient.ROOT.toString(),EMAIL,"").equals(SECRET));
    check(CredentialsStore.resolvePassword(s,DavClient.ROOT.toString(),"new@example.invalid","").isEmpty());
    check(CredentialsStore.resolvePassword(s,"https://example.invalid/",EMAIL,"").isEmpty());
    check(CredentialsStore.resolvePassword(s,DavClient.ROOT.toString(),EMAIL,"new").equals("new"));
    // Mock authentication/network failure: unverified replacement does not reach save.
    String old=p.getString("v2Cipher","");try{CredentialsStore.verifyAndSave(c,DavClient.ROOT.toString(),EMAIL,"bad",()->{throw new java.io.IOException("synthetic connection failure");});throw new AssertionError("must fail");}catch(java.io.IOException expected){checks++;}
    check(p.getString("v2Cipher","").equals(old)&&CredentialsStore.read(c).password.equals(SECRET));
    // Explicit successful new credentials save and explicit clear (no cloud calls).
    check(CredentialsStore.verifyAndSave(c,DavClient.ROOT.toString(),EMAIL,"new",()->"mock-success").equals("mock-success"));check(CredentialsStore.read(c).password.equals("new"));
    CredentialsStore.clear(c);check(CredentialsStore.read(c)==null&&!CredentialsStore.hasSaved(c));
   }
   report.putString("stream","\n"+phase+": "+checks+" checks passed\n");finish(Activity.RESULT_OK,report);
  }catch(Throwable ex){report.putString("stream","\nTest failed: "+ex.getClass().getSimpleName()+" "+ex.getMessage()+"\n");finish(Activity.RESULT_CANCELED,report);}
 }
}
