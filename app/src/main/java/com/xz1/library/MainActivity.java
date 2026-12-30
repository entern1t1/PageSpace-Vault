package com.xz1.library;

import android.app.*;
import android.os.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.graphics.Color;
import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import android.graphics.drawable.RippleDrawable;import android.content.res.ColorStateList;
import android.text.*;
import android.view.*;
import android.widget.*;
import okhttp3.HttpUrl;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    int BG,INK,ACCENT,MUTED,CARD,CHIP,BORDER,ON_ACCENT;boolean dark;
    static final int PICK=71, SAVE=72;
    final ExecutorService executor=Executors.newSingleThreadExecutor();
    DavClient client; HttpUrl folder=DavClient.ROOT;
    List<DavClient.Item> all=new ArrayList<>(), visible=new ArrayList<>();
    EditText search; TextView status,pathText; ListView list; BaseAdapter adapter;TextView countText,empty;ProgressBar progress;
    boolean global=false; Button scope; Button up,refresh,upload,newFolder,login; boolean busy=false;
    DavClient.Item pendingDownload; HttpUrl pendingUploadFolder; PreparedUpload waitingUpload;
    volatile boolean retryLoad=false;
    android.net.ConnectivityManager manager;
    android.net.ConnectivityManager.NetworkCallback networkCallback;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        try{makeUi();}catch(RuntimeException|LinkageError e){android.util.Log.e("YejianCloud","Enhanced layout fallback",e);makeCompatUi();}
        try{client=CredentialsStore.load(this);}catch(Exception ignored){status.setText("已保存登录暂不可用，请重新输入一次密码");}
        if(client==null)credentials();else load();
        try{manager=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);networkCallback=new android.net.ConnectivityManager.NetworkCallback(){@Override public void onAvailable(android.net.Network n){runOnUiThread(()->{if(client!=null&&retryLoad&&!busy&&!isDestroyed()&&!isFinishing())load();});}};manager.registerDefaultNetworkCallback(networkCallback);}catch(Exception ignored){}
    }
    @Override public void onResume(){super.onResume();if(client!=null&&retryLoad&&!busy)load();}

    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextColor(INK);t.setTextSize(size);t.setIncludeFontPadding(false);return t;}
    GradientDrawable shape(int fill,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    android.graphics.drawable.Drawable press(int fill,int radius,int stroke){android.graphics.drawable.StateListDrawable d=new android.graphics.drawable.StateListDrawable();d.addState(new int[]{android.R.attr.state_pressed},shape(CHIP,radius,stroke));d.addState(new int[]{},shape(fill,radius,stroke));return d;}
    LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    Button button(String s,Runnable action){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);b.setTypeface(null,Typeface.BOLD);b.setMinHeight(0);b.setMinimumHeight(0);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(12),0,dp(12),0);b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{MUTED,ACCENT}));b.setBackground(press(CHIP,17,0));b.setOnClickListener(v->action.run());return b;}
    void primary(Button b){b.setBackground(press(ACCENT,23,0));b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xffb5c5d5,ON_ACCENT}));}
    LinearLayout.LayoutParams space(int w,int h,int top){LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(w,h);q.topMargin=dp(top);return q;}
    void makeUi(){
        dark=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        BG=dark?0xff11151c:0xfff5f6f8;INK=dark?0xffe8ecf3:0xff182231;ACCENT=dark?0xffa9c7ff:0xff315d9c;MUTED=dark?0xffa6b0bf:0xff657181;CARD=dark?0xff1b222d:0xffffffff;CHIP=dark?0xff263447:0xffe7edf7;BORDER=dark?0xff2a3543:0xffe0e6ee;ON_ACCENT=dark?0xff0b2854:Color.WHITE;
        Window window=getWindow();window.setStatusBarColor(BG);window.setNavigationBarColor(BG);
        window.getDecorView().setSystemUiVisibility(dark?0:(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        LinearLayout root=vertical();root.setPadding(dp(18),dp(12),dp(18),dp(9));root.setBackgroundColor(BG);        LinearLayout titlebar=horizontal();LinearLayout label=vertical();TextView brand=text("页间  /  CLOUD",11);brand.setTextColor(ACCENT);brand.setLetterSpacing(.13f);brand.setTypeface(null,Typeface.BOLD);label.addView(brand);TextView title=text("云端书库",28);title.setTypeface(null,Typeface.BOLD);label.addView(title,space(-1,-2,5));titlebar.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        login=button("账号",this::account);titlebar.addView(login,new LinearLayout.LayoutParams(dp(66),dp(42)));root.addView(titlebar);
        LinearLayout pathCard=vertical();pathCard.setPadding(dp(14),dp(13),dp(14),dp(12));pathCard.setBackground(shape(CARD,23,BORDER));
        LinearLayout meta=horizontal();TextView current=text("当前位置",11);current.setTextColor(MUTED);meta.addView(current,new LinearLayout.LayoutParams(0,-2,1));TextView service=text("StowDrive",11);service.setTextColor(ACCENT);meta.addView(service);pathCard.addView(meta);
        pathText=text("/Books",17);pathText.setTypeface(null,Typeface.BOLD);pathText.setMaxLines(1);pathText.setEllipsize(TextUtils.TruncateAt.END);pathCard.addView(pathText,space(-1,-2,8));
        LinearLayout top=horizontal();up=button("‹  上一级",()->{if(!busy){folder=DavClient.parent(folder);load();}});refresh=button("↻  刷新",this::load);
        LinearLayout.LayoutParams t1=new LinearLayout.LayoutParams(0,dp(43),1);t1.rightMargin=dp(5);top.addView(up,t1);LinearLayout.LayoutParams t2=new LinearLayout.LayoutParams(0,dp(43),1);t2.leftMargin=dp(5);top.addView(refresh,t2);pathCard.addView(top,space(-1,-2,12));root.addView(pathCard,space(-1,-2,17));
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);search.setHint("搜索当前目录");search.setTextColor(INK);search.setHintTextColor(MUTED);search.setPadding(dp(15),0,dp(12),0);search.setBackground(shape(CARD,19,BORDER));search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){render();}public void afterTextChanged(Editable e){}});
        LinearLayout tools=horizontal();LinearLayout.LayoutParams f1=new LinearLayout.LayoutParams(0,dp(46),1);f1.rightMargin=dp(8);tools.addView(search,f1);scope=button("全库搜索",()->{if(global){search.setText("");load();}else scan();});tools.addView(scope,new LinearLayout.LayoutParams(dp(92),dp(46)));root.addView(tools,space(-1,-2,12));
        LinearLayout listHeader=horizontal();TextView files=text("文件与书籍",15);files.setTypeface(null,Typeface.BOLD);listHeader.addView(files,new LinearLayout.LayoutParams(0,-2,1));countText=text("0 项",12);countText.setTextColor(MUTED);listHeader.addView(countText);root.addView(listHeader,space(-1,-2,17));
        FrameLayout area=new FrameLayout(this);list=new ListView(this);list.setDivider(null);list.setDividerHeight(0);list.setPadding(0,dp(4),0,dp(4));list.setClipToPadding(false);list.setVerticalScrollBarEnabled(false);
        adapter=new BaseAdapter(){public int getCount(){return visible.size();}public Object getItem(int p){return visible.get(p);}public long getItemId(int p){return p;}public View getView(int pos,View recycled,android.view.ViewGroup parent){if(pos>=visible.size())return text("",14);try{Row row=recycled instanceof Row?(Row)recycled:new Row();row.bind(visible.get(pos));return row;}catch(RuntimeException|LinkageError ex){android.util.Log.e("YejianCloud","File row fallback",ex);return nativeRow(pos);}}};
        list.setAdapter(adapter);list.setOnItemClickListener((p,v,pos,id)->{if(busy||pos>=visible.size())return;DavClient.Item i=visible.get(pos);if(i.folder){folder=i.url;search.setText("");load();}else bookMenu(i);});
        area.addView(list,new FrameLayout.LayoutParams(-1,-1));empty=text("连接云端后显示书籍",14);empty.setTextColor(MUTED);empty.setGravity(Gravity.CENTER);area.addView(empty,new FrameLayout.LayoutParams(-1,-1));root.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout footer=horizontal();upload=button("＋  上传书籍",this::pickUpload);primary(upload);newFolder=button("新建文件夹",this::folderDialog);LinearLayout.LayoutParams foot1=new LinearLayout.LayoutParams(0,dp(52),1);foot1.rightMargin=dp(6);footer.addView(upload,foot1);LinearLayout.LayoutParams foot2=new LinearLayout.LayoutParams(0,dp(52),1);foot2.leftMargin=dp(6);footer.addView(newFolder,foot2);root.addView(footer,space(-1,-2,8));
        LinearLayout state=horizontal();progress=new ProgressBar(this,null,android.R.attr.progressBarStyleSmall);LinearLayout.LayoutParams prog=new LinearLayout.LayoutParams(dp(16),dp(16));prog.rightMargin=dp(7);state.addView(progress,prog);status=text("未连接",12);status.setTextColor(MUTED);status.setMaxLines(1);status.setEllipsize(TextUtils.TruncateAt.END);state.addView(status,new LinearLayout.LayoutParams(0,dp(20),1));root.addView(state,space(-1,-2,8));setContentView(root);controls();
    }
    View nativeRow(int pos){TextView row=new TextView(this);row.setTextColor(INK);row.setTextSize(15);row.setPadding(dp(14),dp(17),dp(14),dp(17));if(pos<visible.size()){DavClient.Item i=visible.get(pos);row.setText((i.folder?"文件夹 · ":"书籍 · ")+(global?displayPath(i):i.name));}return row;}
    void account(){
        if(busy)return;
        if(client==null&&!CredentialsStore.hasSaved(this)){credentials();return;}
        new AlertDialog.Builder(this).setTitle("StowDrive 账号").setMessage("登录信息已加密保存在本机。重新启动时自动连接，网络错误不会删除密码。").setItems(new String[]{"连接或修改账号","退出并清除保存的登录"},(d,w)->{if(w==0)credentials();else confirmSignOut();}).setNegativeButton("取消",null).show();
    }
    void confirmSignOut(){
        new AlertDialog.Builder(this).setTitle("退出并清除登录？").setMessage("仅移除此设备保存的登录信息，不影响云端书籍。").setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->{
            try{CredentialsStore.clear(this);}catch(Exception e){new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton("确定",null).show();return;}
            client=null;retryLoad=false;global=false;all.clear();search.setText("");render();controls();pathText.setText("/Books");status.setText("已退出");
        }).show();
    }
    void makeCompatUi(){
        LinearLayout root=vertical();root.setPadding(dp(16),dp(12),dp(16),dp(8));root.setBackgroundColor(BG);
        TextView title=text("页间云库",26);title.setTypeface(null,Typeface.BOLD);root.addView(title);root.addView(text("StowDrive / Books",12));
        LinearLayout top=horizontal();up=new Button(this);up.setText("上一级");up.setOnClickListener(v->{if(!busy){folder=DavClient.parent(folder);load();}});refresh=new Button(this);refresh.setText("刷新");refresh.setOnClickListener(v->load());login=new Button(this);login.setText("账号");login.setOnClickListener(v->account());for(Button b:new Button[]{up,refresh,login})top.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));root.addView(top);
        pathText=text("/Books",15);root.addView(pathText);search=new EditText(this);search.setSingleLine(true);search.setHint("搜索当前目录");search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){render();}public void afterTextChanged(Editable e){}});
        LinearLayout tools=horizontal();tools.addView(search,new LinearLayout.LayoutParams(0,dp(48),1));scope=new Button(this);scope.setText("全库搜索");scope.setOnClickListener(v->{if(global){search.setText("");load();}else scan();});tools.addView(scope);root.addView(tools);countText=text("0 项",12);root.addView(countText);
        FrameLayout area=new FrameLayout(this);list=new ListView(this);adapter=new BaseAdapter(){public int getCount(){return visible.size();}public Object getItem(int p){return visible.get(p);}public long getItemId(int p){return p;}public View getView(int p,View old,android.view.ViewGroup par){return nativeRow(p);}};list.setAdapter(adapter);
        list.setOnItemClickListener((parent,v,pos,id)->{if(busy||pos>=visible.size())return;DavClient.Item i=visible.get(pos);if(i.folder){folder=i.url;search.setText("");load();}else bookMenu(i);});area.addView(list,new FrameLayout.LayoutParams(-1,-1));empty=text("",14);empty.setGravity(Gravity.CENTER);area.addView(empty,new FrameLayout.LayoutParams(-1,-1));root.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout foot=horizontal();upload=new Button(this);upload.setText("上传书籍");upload.setOnClickListener(v->pickUpload());newFolder=new Button(this);newFolder.setText("新建文件夹");newFolder.setOnClickListener(v->folderDialog());foot.addView(upload,new LinearLayout.LayoutParams(0,dp(48),1));foot.addView(newFolder,new LinearLayout.LayoutParams(0,dp(48),1));root.addView(foot);progress=new ProgressBar(this);root.addView(progress,new LinearLayout.LayoutParams(dp(18),dp(18)));status=text("未连接",12);root.addView(status);setContentView(root);controls();
    }    final class Row extends LinearLayout{
        final ImageView icon;final TextView name,subtitle;
        Row(){super(MainActivity.this);setOrientation(VERTICAL);setPadding(0,dp(4),0,dp(4));LinearLayout card=horizontal();card.setPadding(dp(12),dp(12),dp(11),dp(12));card.setBackground(press(CARD,17,BORDER));icon=new ImageView(MainActivity.this);icon.setPadding(dp(10),dp(10),dp(10),dp(10));icon.setBackground(shape(CHIP,13,0));icon.setColorFilter(ACCENT);card.addView(icon,new LinearLayout.LayoutParams(dp(44),dp(44)));LinearLayout words=vertical();words.setPadding(dp(12),0,dp(8),0);name=text("",15);name.setTypeface(null,Typeface.BOLD);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);subtitle=text("",11);subtitle.setTextColor(MUTED);subtitle.setMaxLines(1);subtitle.setEllipsize(TextUtils.TruncateAt.END);words.addView(subtitle,space(-1,-2,5));card.addView(words,new LinearLayout.LayoutParams(0,-2,1));TextView arrow=text("›",24);arrow.setTextColor(MUTED);arrow.setGravity(Gravity.CENTER);card.addView(arrow,new LinearLayout.LayoutParams(dp(22),dp(38)));addView(card,new LinearLayout.LayoutParams(-1,-2));}
        void bind(DavClient.Item i){icon.setImageResource(i.folder?R.drawable.ic_folder:R.drawable.ic_book);name.setText(i.name);subtitle.setText(i.folder?"文件夹":(i.name.toLowerCase(Locale.ROOT).endsWith(".pdf")?"PDF":"EPUB")+(global?"  ·  "+displayPath(i):"  ·  云端书籍"));}
    }
    void controls(){boolean ok=client!=null&&!busy;scope.setEnabled(ok);scope.setText(global?"返回目录":"全库搜索");up.setEnabled(ok&&!global&&!DavClient.samePath(folder,DavClient.ROOT));refresh.setEnabled(ok);upload.setEnabled(ok&&!global);newFolder.setEnabled(ok&&!global);login.setEnabled(!busy);list.setEnabled(!busy);progress.setVisibility(busy?View.VISIBLE:View.GONE);renderEmpty();}
    void renderEmpty(){if(empty==null)return;empty.setVisibility(visible.isEmpty()?View.VISIBLE:View.GONE);if(busy)empty.setText("正在读取云端…");else if(client==null)empty.setText("轻触右上角账号，连接云端书库");else if(search.getText().length()>0)empty.setText("没有匹配的书籍");else empty.setText("这个目录还没有书籍");}    void credentials(){
        if(busy)return;
        CredentialsStore.Saved prior=null;try{prior=CredentialsStore.read(this);}catch(Exception ignored){}
        final CredentialsStore.Saved stored=prior;
        LinearLayout f=new LinearLayout(this);f.setOrientation(LinearLayout.VERTICAL);f.setPadding(dp(20),0,dp(20),0);
        EditText user=new EditText(this);user.setSingleLine(true);user.setHint("StowDrive 账号");user.setInputType(33);
        if(stored!=null)user.setText(stored.user);
        EditText password=new EditText(this);password.setSingleLine(true);password.setHint(stored==null?"WebDAV 应用密码":"已保存密码（留空继续使用）");password.setInputType(129);password.setSaveEnabled(false);
        f.addView(user);f.addView(password);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("连接 StowDrive").setMessage("使用专用 WebDAV 应用密码。验证成功后自动加密保存至本机，之后无需重复登录。").setView(f).setNegativeButton("取消",null).setPositiveButton("连接",null).create();
        dlg.setOnShowListener(d->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String mail=user.getText().toString().trim(),secret=CredentialsStore.resolvePassword(stored,DavClient.ROOT.toString(),mail,password.getText().toString());
            if(mail.isEmpty()){user.setError("请输入账号");return;}
            if(secret.isEmpty()){password.setError("请输入此账号的应用密码");return;}
            dlg.dismiss();password.setText("");
            DavClient candidate=new DavClient(mail,secret);
            run("验证并保存登录…",()->CredentialsStore.verifyAndSave(this,DavClient.ROOT.toString(),mail,secret,()->candidate.list(DavClient.ROOT)),
                rows->{client=candidate;retryLoad=false;folder=DavClient.ROOT;all=rows;search.setText("");render();controls();status.setText("已连接 · 登录已安全保存");});
        }));dlg.show();
    }
    interface Work<T>{T call()throws Exception;}
    interface Done<T>{void accept(T v);}
    <T> void run(String label,Work<T> work,Done<T> done){
        if(busy)return;busy=true;status.setText(label);controls();
        executor.execute(()->{try{T result=work.call();runOnUiThread(()->{if(isFinishing()||isDestroyed()){if(result instanceof PreparedUpload)((PreparedUpload)result).file.delete();return;}busy=false;status.setText("就绪");controls();done.accept(result);});}
            catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;controls();String msg=e.getMessage();status.setText("操作失败");new AlertDialog.Builder(this).setTitle("操作失败").setMessage(msg==null?"请检查连接":msg).setPositiveButton("确定",null).show();});}});
    }
    void render(){
        if(adapter==null)return;visible.clear();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        for(DavClient.Item i:all)if((global?displayPath(i):i.name).toLowerCase(Locale.ROOT).contains(q))visible.add(i);
        adapter.notifyDataSetChanged();countText.setText(visible.size()+" 项");renderEmpty();
    }    String displayPath(DavClient.Item i){return Uri.decode(i.url.encodedPath()).replaceFirst("^/dav/Books/","");}
    void scan(){
        DavClient c=client;
        run("扫描云端目录…",()->{
            List<DavClient.Item> result=new ArrayList<>();ArrayDeque<HttpUrl> queue=new ArrayDeque<>();queue.add(DavClient.ROOT);
            Set<HttpUrl> visited=new HashSet<>();
            while(!queue.isEmpty()){
                if(Thread.currentThread().isInterrupted())throw new IOException("已取消");
                HttpUrl u=queue.remove();if(!visited.add(u))continue;
                if(visited.size()>1500||result.size()>30000)throw new IOException("书库过大，请按目录浏览");
                for(DavClient.Item i:c.list(u)){if(i.folder)queue.add(i.url);else result.add(i);}
            }return result;
        },rows->{global=true;all=rows;pathText.setText("全部书籍");search.setHint("搜索书名、作者或路径");controls();render();status.setText("全库 "+rows.size()+" 本");});
    }
    void load(){
        global=false;search.setHint("搜索当前目录");
        if(client==null||busy)return;
        final HttpUrl requested=folder; final DavClient c=client;
        all=new ArrayList<>();render();
        pathText.setText(android.net.Uri.decode(requested.encodedPath()).replaceFirst("^/dav",""));
        retryLoad=false;run("读取云端…",()->{try{return c.list(requested);}catch(Exception e){retryLoad=true;throw e;}},rows->{all=rows;render();status.setText("当前目录 "+rows.size()+" 项");});
    }
    void bookMenu(DavClient.Item item){
        new AlertDialog.Builder(this).setTitle(item.name).setItems(new String[]{"下载到手机","删除云端书籍"},(d,i)->{
            if(i==0)pickDownload(item);else new AlertDialog.Builder(this).setTitle("确认删除")
              .setMessage("确定删除 "+displayPath(item)+"？\n仅删除 StowDrive Books 中该文件，可能不可恢复。")
              .setNegativeButton("取消",null).setPositiveButton("删除",(dialog,w)->run("正在删除…",()->{client.delete(item);return true;},v->load())).show();
        }).show();
    }
    void pickDownload(DavClient.Item item){
        pendingDownload=item;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(item.name.toLowerCase(Locale.ROOT).endsWith(".pdf")?"application/pdf":"application/epub+zip");i.putExtra(Intent.EXTRA_TITLE,item.name);
        startActivityForResult(i,SAVE);
    }
    void pickUpload(){
        if(client==null||busy)return;pendingUploadFolder=folder;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/epub+zip","application/pdf","application/octet-stream"});startActivityForResult(i,PICK);
    }
    void folderDialog(){
        if(client==null||busy)return;
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("国家或作者目录");
        new AlertDialog.Builder(this).setTitle("新建文件夹").setView(name).setNegativeButton("取消",null).setPositiveButton("创建",(d,w)->{String n=name.getText().toString().trim();HttpUrl at=folder;run("创建文件夹…",()->{client.mkdir(at,n);return true;},v->load());}).show();
    }
    String name(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst())return c.getString(0);
        }return null;
    }
    static final class PreparedUpload {
        final File file;final String name;final HttpUrl original;final BookMetadata.Result meta;final DavClient.Destination dest;
        PreparedUpload(File f,String n,HttpUrl o,BookMetadata.Result m,DavClient.Destination d){file=f;name=n;original=o;meta=m;dest=d;}
    }
    void prepareUpload(Uri uri,String n,HttpUrl at){
        final DavClient c=client;
        run("识别作者与分类…",()->{
            File tmp=File.createTempFile("upload-",".tmp",getCacheDir());boolean done=false;
            try{
                try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(tmp)){
                    if(in==null)throw new IOException("无法读取文件");byte[] buf=new byte[32768];int k;long total=0;
                    while((k=in.read(buf))!=-1){if(Thread.currentThread().isInterrupted())throw new IOException("已取消");total+=k;if(total>DavClient.LIMIT)throw new IOException("超过100MB限制");out.write(buf,0,k);}
                    if(total==0)throw new IOException("文件为空");
                }
                BookMetadata.Result m=BookMetadata.inspect(tmp,n);DavClient.Destination d;
                try{d=c.suggest(m);}catch(Exception error){if(Thread.currentThread().isInterrupted())throw error;d=new DavClient.Destination(m.country,m.author,"未能检查现有云端目录，上传前仍会检查");}
                PreparedUpload p=new PreparedUpload(tmp,n,at,m,d);done=true;return p;
            }finally{if(!done)tmp.delete();}
        },this::confirmUpload);
    }
    void confirmUpload(PreparedUpload p){
        waitingUpload=p;LinearLayout box=vertical();box.setPadding(dp(22),dp(4),dp(22),dp(8));
        TextView detail=text(p.name+"\n"+p.meta.authorSource+"\n"+p.meta.countrySource+"\n"+p.dest.note,13);detail.setTextColor(MUTED);box.addView(detail);
        CheckBox auto=new CheckBox(this);auto.setText("按国家 / 作者自动归档");auto.setChecked(true);box.addView(auto);
        TextView countryLabel=text("国家目录",12);box.addView(countryLabel);
        EditText nation=new EditText(this);nation.setSingleLine(true);nation.setText(p.dest.country);nation.setTextSize(15);nation.setHint("例如：中国、俄国");box.addView(nation);
        TextView authorLabel=text("作者目录",12);box.addView(authorLabel);
        EditText writer=new EditText(this);writer.setSingleLine(true);writer.setText(p.dest.author);writer.setTextSize(15);writer.setHint("例如：托尔斯泰");box.addView(writer);
        TextView path=text("",13);path.setTextColor(ACCENT);path.setPadding(0,dp(10),0,dp(8));box.addView(path);
        TextView warning=text("请确认归档信息。缺失的目录会在上传时创建；同名书籍不会覆盖。",12);warning.setTextColor(MUTED);box.addView(warning);
        Runnable preview=()->{boolean byAuthor=auto.isChecked();nation.setEnabled(byAuthor);writer.setEnabled(byAuthor);countryLabel.setEnabled(byAuthor);authorLabel.setEnabled(byAuthor);path.setText(byAuthor?"Books / "+nation.getText().toString().trim()+" / "+writer.getText().toString().trim()+" / "+p.name:Uri.decode(p.original.encodedPath()).replaceFirst("^/dav/","")+"/"+p.name);};
        TextWatcher change=new TextWatcher(){public void beforeTextChanged(CharSequence x,int a,int b,int c){}public void onTextChanged(CharSequence x,int a,int b,int c){preview.run();}public void afterTextChanged(Editable e){}};nation.addTextChangedListener(change);writer.addTextChangedListener(change);auto.setOnCheckedChangeListener((b,on)->preview.run());preview.run();
        ScrollView scroll=new ScrollView(this);scroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("确认归档上传").setView(scroll).setNegativeButton("取消",null).setPositiveButton("上传",null).create();
        final boolean[] accepted={false};dialog.setOnDismissListener(d->{if(!accepted[0])p.file.delete();if(waitingUpload==p)waitingUpload=null;});
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            final boolean classify=auto.isChecked();String country=nation.getText().toString().trim(),author=writer.getText().toString().trim();
            if(classify&&!BookMetadata.validSegment(country)){nation.setError("请填写有效目录名称");return;}if(classify&&!BookMetadata.validSegment(author)){writer.setError("请填写有效作者名称");return;}
            if(client==null||busy)return;final DavClient c=client;accepted[0]=true;waitingUpload=null;dialog.dismiss();
            run(classify?"检查分类目录并上传…":"上传中…",()->{
                try{HttpUrl destination=classify?c.classificationFolder(country,author):p.original;c.upload(destination,p.name,p.file);return destination;}
                finally{p.file.delete();}
            },target->{folder=target;search.setText("");load();});
        }));dialog.show();
    }    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||client==null)return;
        Uri uri=data.getData();
        if(request==SAVE&&pendingDownload!=null){DavClient.Item item=pendingDownload;pendingDownload=null;
            run("下载中…",()->{try(OutputStream out=getContentResolver().openOutputStream(uri,"w")){if(out==null)throw new IOException("不能创建文件");client.download(item,out);}return true;},v->status.setText("下载完成"));
        }else if(request==PICK&&pendingUploadFolder!=null){
            String n;try{n=name(uri);}catch(Exception e){pendingUploadFolder=null;status.setText("无法读取所选文件");return;}HttpUrl at=pendingUploadFolder;pendingUploadFolder=null;
            if(n==null||!(n.toLowerCase(Locale.ROOT).endsWith(".epub")||n.toLowerCase(Locale.ROOT).endsWith(".pdf"))){status.setText("请选择 EPUB/PDF");return;}
            prepareUpload(uri,n,at);
        }
    }
    @Override protected void onDestroy(){try{if(manager!=null&&networkCallback!=null)manager.unregisterNetworkCallback(networkCallback);}catch(Exception ignored){}if(waitingUpload!=null)waitingUpload.file.delete();super.onDestroy();executor.shutdownNow();}
}
