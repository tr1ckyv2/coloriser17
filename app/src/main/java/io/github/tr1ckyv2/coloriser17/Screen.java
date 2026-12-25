package io.github.tr1ckyv2.coloriser17;
import dev.coloriser17.BuildConfig;
import dev.coloriser17.R;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import io.noties.markwon.*;
import io.noties.markwon.core.MarkwonTheme;
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin;
import java.util.*;
import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.time.LocalDate;

public abstract class Screen extends androidx.activity.ComponentActivity {
    static volatile int matched=-1;
    static volatile boolean runningStyle;
    static volatile boolean textReached;
    static volatile String styleStatus="";
    private static WeakReference<Screen> active=new WeakReference<>(null);
    private static boolean attached;
    final Handler main=new Handler(Looper.getMainLooper());
    boolean night,visible;
    Appearance appearance;
    final GlassDialogs dialogs=new GlassDialogs();
    SharedPreferences local;
    private String pending="";
    private int mode;
    static final int AUTO=0,MANUAL=1;
    private final Runnable auto=()->{
        if(!visible||mode==MANUAL)return;
        if(autoEnabled())probe(AUTO);
    };
    private final Runnable timeout=()->failed("系统界面未响应，请检查作用域和 LSPosed 安全模式，避免连续重启");
    private static volatile boolean rootBusy;
    private static volatile int systemPid;
    static String protection="";
    void readProtection(Intent intent){
        if(!intent.hasExtra(Protection.NOTICE))return;
        String message=intent.getStringExtra(Protection.NOTICE);
        if(message==null||message.length()>2048)return;
        systemPid=intent.getIntExtra(Protection.PID,0);
        if(message.equals(protection))return;
        protection=message;
        refreshPage();
    }
    private void rootRestart(){
        if(rootBusy){toast("正在重启系统界面");return;}
        rootBusy=true;
        new Thread(()->{
            // Fixed command, no intent extras, user input or package arguments.
            String result="没有 Root 权限，请在 Root 管理器中授权后重试";
            try{
                java.lang.Process proc=new ProcessBuilder("su","-c",
                    "[ \"$(id -u)\" = 0 ] || exit 1; p=$(pidof com.android.systemui); case \"$p\" in ''|*[!0-9]*) exit 2;; esac; "+
                    "[ \"$p\" -gt 1 ] && [ \"$(tr -d '\\000' < /proc/$p/cmdline)\" = com.android.systemui ] "+
                    "&& [ \"$(getprop sys.boot_completed)\" = 1 ] && kill -TERM \"$p\" || exit 3; "+
                    "for i in 1 2 3 4 5 6 7 8; do sleep 1; n=$(pidof com.android.systemui); "+
                    "if [ -n \"$n\" ] && [ \"$n\" != \"$p\" ]; then exit 0; fi; done; exit 4").start();
                if(!proc.waitFor(35,java.util.concurrent.TimeUnit.SECONDS)){proc.destroy();result="Root 请求超时";}
                else if(proc.exitValue()==0||proc.exitValue()==4){
                    result=proc.exitValue()==0?"系统界面已重启":"未能确认系统界面已启动";
                }
                else if(proc.exitValue()==2||proc.exitValue()==3)result="未找到唯一的系统界面进程，已取消";
            }catch(Exception ignored){ModuleLog.error("重启系统界面",ignored);}
            String note=result;
            main.post(()->{rootBusy=false;if(visible){toast(note);scheduleCheck();}});
        },"ScopeRestart").start();
    }
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            try{
                if(pending.isEmpty()||!pending.equals(i.getStringExtra("probe")))return;
                String summary=i.getStringExtra("summary");
                if(summary==null||summary.length()>Protocol.SUMMARY_LIMIT)return;
                String display=i.getStringExtra("displayDetails");
                if(display!=null&&!display.isEmpty()&&display.length()<=Protocol.DISPLAY_LIMIT)
                    summary+="\n\n"+display;
                String clock=i.getStringExtra("clockDetails");
                if(clock!=null&&!clock.isEmpty()&&clock.length()<=Protocol.CLOCK_LIMIT)
                    summary+="\n\n"+clock;
                String module=i.getStringExtra("moduleDetails");
                if(module!=null&&!module.isEmpty()&&module.length()<=Protocol.MODULE_LIMIT)
                    summary+="\n\n"+module;
                else if(mode==MANUAL)summary+="\n\n未收到全模块诊断，请确认系统界面已加载新版模块。";
                pending="";main.removeCallbacks(timeout);
                boolean version=BuildConfig.VERSION_NAME.equals(i.getStringExtra("version"));
                if(version)readProtection(i);
                matched=version&&!Protection.BOOT.equals(protection)?i.getIntExtra("features",0)&Match.ALL:-1;
                runningStyle=i.getBooleanExtra("style",false);
                textReached=version&&i.getBooleanExtra("textReached",false);
                styleStatus=version?i.getStringExtra("styleStatus"):"";
                boolean ok=matched==Match.ALL&&i.getBooleanExtra("ok",false);
                String result=version?Match.status(matched):"系统界面仍在运行旧版本";
                if(version&&!i.getBooleanExtra("styleOk",false))result+=" · "+styleStatus;
                if(version&&!protection.isEmpty())result="运行保护 · "+protection;
                finishProbe(ok,result,summary);
            }catch(Throwable error){ModuleLog.error("接收诊断",error);failed("无法读取模块响应");}
        }
    };
    private void failed(String why){
        matched=-1;
        pending="";main.removeCallbacks(timeout);
        finishProbe(false,why,"");
    }
    boolean autoEnabled(){return local.getBoolean("auto",true);}
    void scheduleCheck(){
        main.removeCallbacks(auto);
        if(autoEnabled())main.postDelayed(auto,2200);
    }
    void probe(int purpose){
        if(!visible)return;
        main.removeCallbacks(auto);main.removeCallbacks(timeout);
        mode=purpose;pending="";
        if(purpose==MANUAL)onCollecting();
        matched=Match.ALL;runningStyle=true;textReached=true;
        main.post(()->finishProbe(true,"本机设置",""));
    }
    private void finishProbe(boolean ok,String result,String details){
        int task=mode;mode=AUTO;pending="";main.removeCallbacks(timeout);
        ModuleLog.event("适配检查",(task==MANUAL?"手动 ":"自动 ")+result);
        if(task==MANUAL||(!ok&&autoEnabled()&&(local.getString("report","").isEmpty()
                ||!result.equals(local.getString("result",""))||System.currentTimeMillis()-local.getLong("last",0)>120000))){
            String time=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA).format(new Date());
            String report=getString(R.string.title)+" "+BuildConfig.VERSION_NAME+" · "+(task==MANUAL?I18n.INSTANCE.t("手动收集"):I18n.INSTANCE.t("自动诊断"))+"\n"+time+
                "\n\n"+I18n.INSTANCE.t("检查结果")+"\n"+I18n.INSTANCE.t(result)+"\n\n"+I18n.INSTANCE.t("运行环境")+"\n"+environment()+"\n\n"+I18n.INSTANCE.t("模块设置")+"\n"+settings()+
                (details.isEmpty()?"":"\n\n"+I18n.INSTANCE.t("系统界面反馈")+"\n"+I18n.INSTANCE.t(details));
            local.edit().putString("report",report).putString("stamp",time).putString("result",result)
                .putLong("last",System.currentTimeMillis()).remove("survey").apply();
            Survey.inspect(getApplicationContext(),local,report,()->main.post(()->{
                Screen current=active.get();
                if(current instanceof Details&&current.visible)current.refreshPage();
            }));
        }
        onResult(ok,result);
    }
    void onResult(boolean ok,String result){}
    void onCollecting(){}
    void refreshPage(){}
    String framework(){ return I18n.INSTANCE.t("本机设置"); }
    String systemVersion(){
        try{
            android.content.pm.PackageInfo p=getPackageManager().getPackageInfo(Protocol.SYSTEM,0);
            return p.versionName+" ("+p.getLongVersionCode()+")";
        }catch(Exception e){ModuleLog.error("系统界面版本",e);return I18n.INSTANCE.t("无法读取");}
    }
    String device(){return DeviceNames.current();}
    String androidVersion(){return "Android "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT;}
    String environment(){
        return device()+"  "+Build.DEVICE+"\n"
            +I18n.INSTANCE.t("系统版本")+"  "+Build.DISPLAY+"\n"
            +I18n.INSTANCE.t("系统界面")+"  "+systemVersion()+"\n"
            +I18n.INSTANCE.t("适配检查")+"  "+(matched<0?I18n.INSTANCE.t("尚未取得接口匹配结果"):Match.status(matched))+"\n"
            +I18n.INSTANCE.t("框架")+"  "+framework()+"\n"
            +I18n.INSTANCE.t("安全补丁")+"  "+Build.VERSION.SECURITY_PATCH+"\n"
            +I18n.INSTANCE.t("显示密度")+"  "+getResources().getDisplayMetrics().densityDpi+" dpi";
    }
    String settings(){
        try{
            String scope=I18n.INSTANCE.t("本机");
            SharedPreferences p=getSharedPreferences("icons",MODE_PRIVATE);
            Tuning tuning=new Tuning();
            tuning.read(o->p.getInt(o.key,o.initial));
            int slots=Protocol.ClockSlot.selection(p.getInt(Protocol.CLOCK_SLOTS,-1),p.getInt(Protocol.LEGACY_CLOCK_SLOTS,0));
            StringJoiner badges=new StringJoiner(I18n.INSTANCE.t("、"));
            for(Protocol.ClockSlot slot:Protocol.ClockSlot.values())if((slot.bit&slots)!=0)badges.add(I18n.INSTANCE.t(slot.glyph.title));
            return I18n.INSTANCE.t("系统界面")+"  "+scope+"\n"
                +I18n.INSTANCE.t("内置图标=")+p.getBoolean("style",true)+"\n"
                +I18n.INSTANCE.t("小字隐藏=")+p.getBoolean("hide",true)+"  "+I18n.INSTANCE.t("制式大字=")+p.getBoolean("large",true)+"\n"
                +I18n.INSTANCE.t("箭头隐藏=")+p.getBoolean("arrows",true)+"  "+I18n.INSTANCE.t("VPN 合并=")+p.getBoolean("merge",true)+"\n"
                +I18n.INSTANCE.t("制式苹果字体=")+p.getBoolean(Protocol.APPLE_RAT,false)+"  "+I18n.INSTANCE.t("电池苹果字体=")+p.getBoolean(Protocol.APPLE_BATTERY,false)+"\n"
                +I18n.INSTANCE.t("沉浸式横条=")+p.getBoolean(Protocol.IMMERSIVE_NAV,false)+"  "
                +I18n.INSTANCE.t("长度=")+p.getInt(Protocol.HANDLE_LENGTH,Protocol.LENGTH_DEFAULT)+" dp  "
                +I18n.INSTANCE.t("底部间距=")+p.getInt(Protocol.HANDLE_BOTTOM,Protocol.BOTTOM_DEFAULT)/10f+" dp\n"
                +I18n.INSTANCE.t("充电图标=")+(p.getBoolean("inside",false)?I18n.INSTANCE.t("内置"):I18n.INSTANCE.t("外置"))+"\n"
                +I18n.INSTANCE.t("布局")+"  "+tuning.summary()+"\n"
                +I18n.INSTANCE.t("时钟后图标=")+badges.setEmptyValue(I18n.INSTANCE.t("关闭"))+"  "
                +I18n.INSTANCE.t("定位自动补位=")+p.getBoolean(Protocol.AUTO_LOCATION,true)+"  "
                +I18n.INSTANCE.t("空闲图标=")+I18n.INSTANCE.t(Protocol.Symbol.custom(p.getString(Protocol.CUSTOM,"NONE")).title)+"\n"
                +I18n.INSTANCE.t("专注联动=")+p.getBoolean(Protocol.FOCUS,false)+"  "
                +I18n.INSTANCE.t("胶囊=")+p.getBoolean(Protocol.CAPSULES,false)+"  "
                +I18n.INSTANCE.t("图标动画=")+p.getBoolean(Protocol.ANIMATE,true)+"  "
                +I18n.INSTANCE.t("隐藏通知图标=")+p.getBoolean(Protocol.HIDE_APPS,false);
        }catch(Throwable e){ModuleLog.error("读取设置",e);return I18n.INSTANCE.t("读取失败")+" · "+e.getClass().getSimpleName();}
    }
    void confirm(String title,String message,String button,Runnable run){
        dialogs.confirm(title,message,button,run,null);
    }
    void confirm(String title,String message,String button,Runnable run,View extra){
        dialogs.confirm(title,message,button,run,extra);
    }
    void confirm(String title,String button,Runnable run,View header,View extra){
        dialogs.confirm(title,button,run,header,extra);
    }
    void restart(){
        if(rootBusy){toast("正在重启系统界面");return;}
        confirm("重启系统界面？","使用 Root 重启系统界面，状态栏、导航栏和锁屏会短暂刷新。频繁重启可能触发 LSPosed 安全模式，建议全部调整完成后再重启。","重启系统界面",this::rootRestart);
    }
    void diagnostics(){startActivity(new Intent(this,Details.class));}
    static final Releases.CheckSchedule releaseChecks=new Releases.CheckSchedule();
    void refreshUpdate(){}
    void checkRelease(boolean manual){
        if(true)return;
        if(manual)toast("正在检查 GitHub 最新版本…");
        if(!releaseChecks.start(manual,LocalDate.now()))return;
        ModuleLog.event("更新检查",manual?"手动":"自动");
        SharedPreferences prefs=local;
        new Thread(()->{
            Releases result=Releases.latest();
            new Handler(Looper.getMainLooper()).post(()->{
                ModuleLog.event("更新检查",result.error==null?"获取成功":"获取失败");
                boolean requested=releaseChecks.finish();
                // Save even if the user left the app. A failed check keeps the previous update.
                if(result.error==null){
                    boolean newer=result.newerThan(BuildConfig.VERSION_NAME);
                    prefs.edit().putString("releaseUrl",newer?result.url:null)
                        .putString("releaseNotes",newer?result.notes:null).apply();
                }
                Screen page=active.get();
                if(page==null||!page.visible||page.isFinishing()||page.isDestroyed())return;
                if(requested)page.showRelease(result);
                page.refreshUpdate();
            });
        },"ReleaseCheck").start();
    }
    void showRelease(Releases result){
        if(result.error!=null){
            toast(result.error);
            return;
        }
        if(!result.newerThan(BuildConfig.VERSION_NAME)){
            toast("暂无新版本 · 当前版本 v"+BuildConfig.VERSION_NAME);
            return;
        }
        if(dialogs.busy())return;
        TextView notes=new TextView(this);
        Palette palette=appearance.getPalette();
        notes.setTextSize(14);notes.setTextColor(palette.getPreviewInk());
        notes.setIncludeFontPadding(false);
        notes.setLineSpacing(2f,1.12f);
        int notePadding=Math.round(4*getResources().getDisplayMetrics().density);
        int blockMargin=Math.round(5*getResources().getDisplayMetrics().density);
        notes.setPadding(notePadding,0,notePadding,notePadding);
        notes.setLinkTextColor(palette.getMonochrome()?palette.getPreviewInk():night?0xff95c5ff:0xff1265cf);
        if(result.notes.isBlank())notes.setText("此版本暂未提供更新日志。");
        else try{
            Markwon.builder(this)
                .usePlugin(StrikethroughPlugin.create())
                .usePlugin(new AbstractMarkwonPlugin(){
                    @Override public void configureTheme(MarkwonTheme.Builder builder){
                        builder.blockMargin(blockMargin).headingBreakHeight(0)
                            .headingTextSizeMultipliers(new float[]{1.22f,1.12f,1.06f,1.03f,1.01f,1f});
                    }
                    @Override public void configureConfiguration(MarkwonConfiguration.Builder builder){
                        builder.linkResolver((view,link)->openWebLink(link));
                    }
                }).build().setMarkdown(notes,result.notes);
        }catch(RuntimeException malformed){ModuleLog.error("更新说明",malformed);
            notes.setText(result.notes);
        }
        dialogs.confirm("发现新版本 v"+result.version,
            "当前版本 v"+BuildConfig.VERSION_NAME+" · 安装后请重启系统界面",
            result.apk?"下载 APK":"查看发布页",()->openWebLink(result.url),notes);
        local.edit().putString("releaseShown",result.version).apply();
    }
    void openWebLink(String link){
        android.net.Uri uri=android.net.Uri.parse(link);
        if(uri.getHost()==null||!("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme()))){
            toast("仅支持打开网页链接");
            return;
        }
        try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}
        catch(ActivityNotFoundException|SecurityException e){ModuleLog.error("网页链接",e);toast("无法打开链接，请检查浏览器设置");}
    }
    void toast(String s){Toast.makeText(this,I18n.INSTANCE.t(s),Toast.LENGTH_SHORT).show();}
    boolean launcherHidden(){return local.getBoolean("hideLauncher",false);}
    void setLauncherHidden(boolean hidden){
        local.edit().putBoolean("hideLauncher",hidden).apply();
        applyLauncher(hidden);
    }
    private void applyLauncher(boolean hidden){
        try{
            getPackageManager().setComponentEnabledSetting(
                new ComponentName(this,"dev.coloriser17.Launcher"),
                hidden?android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    :android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                android.content.pm.PackageManager.DONT_KILL_APP);
        }catch(RuntimeException e){ModuleLog.error("启动器图标",e);}
    }
    @Override protected void attachBaseContext(Context base){
        android.content.SharedPreferences bp=base.getSharedPreferences("coloriser17",android.content.Context.MODE_PRIVATE);
        String ch=bp.getString("app_language","");
        java.util.Locale locale=I18n.INSTANCE.localeFor(ch,base.getResources().getConfiguration().getLocales().get(0));
        android.content.res.Configuration cfg=new android.content.res.Configuration(base.getResources().getConfiguration());
        cfg.setLocale(locale);cfg.setLayoutDirection(locale);
        super.attachBaseContext(base.createConfigurationContext(cfg));
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        I18n.INSTANCE.init(this);
        DeviceNames.prepare();
        local=getSharedPreferences("diagnostics",MODE_PRIVATE);
        applyLauncher(local.getBoolean("hideLauncher",false));
        night=(getResources().getConfiguration().uiMode&48)==32;
        appearance=new Appearance(local,night);
        getWindow().getDecorView().setFilterTouchesWhenObscured(true);
        if(!attached){
            attached=true;
            ProcessDiagnostics.app(local);
        }
    }
    @Override protected void onResume(){
        super.onResume();visible=true;active=new WeakReference<>(this);
        ModuleLog.event("前台页面",getClass().getSimpleName());
        registerReceiver(receiver,new IntentFilter(Protocol.RESPONSE),Context.RECEIVER_EXPORTED);
        refreshPage();scheduleCheck();
    }
    @Override protected void onPause(){
        visible=false;pending="";mode=AUTO;main.removeCallbacksAndMessages(null);
        unregisterReceiver(receiver);super.onPause();
    }
}
