package detox;

import android.app.*;
import android.app.usage.UsageEvents;
import android.hardware.display.*;
import android.os.*;
import android.util.AtomicFile;
import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class Main {
    static final String PKG="com.zhiliaoapp.musically";
    static final File DIR=new File("/data/adb/tiktok_detox_state");
    static final File OWN=new File(DIR,"owned");
    static final AtomicFile STATE=new AtomicFile(new File(DIR,"budget"));
    static final String MOD="/data/adb/modules/tiktok_detox/";
    static final Class<?> I=int.class,L=long.class,S=String.class,B=boolean.class;
    static final Class<?>[] NONE={};
    static final class Service {
        final Class<?> api;
        final Object binder;
        Service(String name,String type) throws Exception {
            api=Class.forName(type);
            Object handle=Class.forName("android.os.ServiceManager")
                .getMethod("getService",S).invoke(null,name);
            binder=Class.forName(type+"$Stub").getMethod("asInterface",IBinder.class)
                .invoke(null,handle);
            if(binder==null) throw new IOException(name);
        }
        Object call(String name,Class<?>[] types,Object... args) throws Exception {
            return api.getMethod(name,types).invoke(binder,args);
        }
    }
    final Service pm=new Service("package","android.content.pm.IPackageManager");
    final Service tasks=new Service("activity_task","android.app.IActivityTaskManager");
    final Service power=new Service("power","android.os.IPowerManager");
    final Service window=new Service("window","android.view.IWindowManager");
    final Service usage=new Service("usagestats","android.app.usage.IUsageStatsManager");
    final Handler h=new Handler(Looper.myLooper());
    final String boot=new String(Files.readAllBytes(Paths.get("/proc/sys/kernel/random/boot_id"))).trim();
    Budget b;
    long elapsed, lastWrite;
    boolean warned;
    FileObserver observer;
    Main() throws Exception {}
    static boolean stopped() {
        return !new File(MOD+"module.prop").exists() || new File(MOD+"disable").exists()
            || new File(MOD+"remove").exists() || new File(DIR,"stop").exists();
    }
    static ZoneId zone() throws Exception {
        String id=(String)Class.forName("android.os.SystemProperties")
            .getMethod("get",S).invoke(null,"persist.sys.timezone");
        return id.isEmpty()? ZoneId.systemDefault():ZoneId.of(id);
    }
    void save() throws Exception {
        FileOutputStream stream=STATE.startWrite();
        try {
            b.save(boot,elapsed).store(stream,null);
            STATE.finishWrite(stream);
            lastWrite=elapsed;
        } catch(Exception e) { STATE.failWrite(stream); throw e; }
    }
    boolean installed() throws Exception {
        return (int)pm.call("getPackageUid",new Class[]{S,L,I},PKG,0L,0)>=0;
    }
    boolean suspended() throws Exception {
        return (boolean)pm.call("isPackageSuspendedForUser",new Class[]{S,I},PKG,0);
    }
    static void command(String... args) throws Exception {
        ProcessBuilder pb=new ProcessBuilder(args);
        pb.redirectErrorStream(true).redirectOutput(new File("/dev/null"));
        java.lang.Process p=pb.start();
        if(!p.waitFor(12,TimeUnit.SECONDS)) {
            p.destroyForcibly(); throw new IOException("command timeout");
        }
        if(p.exitValue()!=0) throw new IOException(args[1]+" failed");
    }
    final Gate gate=new Gate(OWN) {
        boolean installed() throws Exception {return Main.this.installed();}
        boolean suspended() throws Exception {return Main.this.suspended();}
        boolean stopping(){return stopped();}
        void suspend(boolean value) throws Exception {
            command("/system/bin/cmd","package",value?"suspend":"unsuspend","--user","0",PKG);
        }
        void closeApp() throws Exception {
            command("/system/bin/am","force-stop","--user","0",PKG);
        }
    };
    boolean top() throws Exception {
        List<?> list=(List<?>)tasks.call("getTasks",new Class[]{I,B,B,I},1,false,false,0);
        if(list.isEmpty()) return false;
        ActivityManager.RunningTaskInfo info=(ActivityManager.RunningTaskInfo)list.get(0);
        return info.topActivity!=null && PKG.equals(info.topActivity.getPackageName());
    }
    void replay(long now) throws Exception {
        if(now<=b.cursor || b.blocked()) return;
        UsageEvents events=(UsageEvents)usage.call("queryEvents",new Class[]{L,L,S},b.cursor,now,"root");
        if(events==null) return; // also returned for an empty interval
        UsageEvents.Event e=new UsageEvents.Event();
        while(events.getNextEvent(e)) {
            if(e.getTimeStamp()<now) b.event(e.getTimeStamp(),e.getEventType(),PKG.equals(e.getPackageName()));
        }
    }
    final Runnable timer=this::tick;
    final Runnable change=this::tick;
    synchronized void notifyChange() {
        if(!h.hasCallbacks(change)) h.postDelayed(change,350);
    }
    void tick() {
        h.removeCallbacks(timer);
        if(stopped()) {
            try { gate.apply(false); } catch(Exception ex) { ex.printStackTrace(); }
            System.exit(0); return;
        }
        try {
            long now=System.currentTimeMillis(), mono=SystemClock.elapsedRealtime();
            ZoneId z=zone();
            boolean initial=b==null;
            if(initial) {
                if(STATE.getBaseFile().exists()) {
                    Properties p=new Properties();
                    try(FileInputStream in=STATE.openRead()){p.load(in);}
                    b=Budget.load(p,boot,mono,now,z);
                } else b=new Budget(now,z);
                elapsed=mono-(now-b.cursor);
            }
            boolean oldActive=b.active,oldLock=b.blocked();
            long oldUsed=b.used, shift=now-b.cursor-(mono-elapsed);
            boolean reset=Math.abs(shift)>2000 || !z.equals(b.zone);
            if(reset) {
                b.advance(b.cursor+mono-elapsed); b.rebase(now,z,shift);
            } else {
                try { replay(now); }
                catch(Exception ex) { if(!warned) {ex.printStackTrace(); warned=true;} }
                b.advance(now);
            }
            elapsed=mono;
            if(!b.blocked()) {
                boolean on=(boolean)power.call("isInteractive",NONE);
                boolean free=on && !(boolean)window.call("isKeyguardLocked",NONE);
                b.sample(free && top(),on,free);
            }
            if(initial || reset || oldActive!=b.active || oldLock!=b.blocked()
               || (oldUsed!=b.used && (!b.active || mono-lastWrite>=60000))) save();
            gate.apply(b.blocked());
            long wait=b.blocked()?Math.min(120000,b.until-b.cursor):
                      b.active?Math.min(60000,b.remaining()):180000;
            wait=Math.min(wait,b.midnight()-b.cursor);
            h.postDelayed(timer,Math.max(50,wait-(SystemClock.elapsedRealtime()-mono)));
        } catch(Exception ex) {
            ex.printStackTrace();
            try { if(b==null || !b.blocked()) gate.apply(false); } catch(Exception ignored) {}
            System.exit(2);
        }
    }
    void run() throws Exception {
        observer=new FileObserver(new File(MOD),FileObserver.CREATE|FileObserver.MOVED_TO|FileObserver.DELETE_SELF) {
            public void onEvent(int mask,String path){notifyChange();}
        };
        observer.startWatching();
        tasks.call("registerTaskStackListener",new Class[]{Class.forName("android.app.ITaskStackListener")},
            new TaskStackListener(){
                public void onTaskStackChanged(){notifyChange();}
                public void onTaskMovedToFront(ActivityManager.RunningTaskInfo info){notifyChange();}
            });
        try {
            new Service("display","android.hardware.display.IDisplayManager").call("registerCallback",
                new Class[]{IDisplayManagerCallback.class},new IDisplayManagerCallback.Stub(){
                    public void onDisplayEvent(int id,int event){if(id==0) notifyChange();}
                    public void onTopologyChanged(DisplayTopology unused){}
                });
        } catch(Exception ex){ex.printStackTrace();}
        tick();
        Looper.loop();
    }
    public static void main(String[] args) throws Exception {
        Looper.prepareMainLooper();
        try(RandomAccessFile file=new RandomAccessFile(new File(DIR,"lock"),"rw");
            java.nio.channels.FileLock lock=file.getChannel().tryLock()) {
            if(lock!=null) new Main().run();
        }
    }
}
