package detox;
import java.time.*;
import java.util.*;

public class BudgetTest {
    static final ZoneId Z=ZoneId.of("Europe/Kyiv");
    static final long T=LocalDate.of(2026,12,18).atStartOfDay(Z).toInstant().toEpochMilli();
    static final long M=60000;
    static Budget fresh(){ Budget b=new Budget(T,Z); b.sample(true,true,true); return b; }
    static void check(String name,boolean ok) {
        if(!ok) throw new AssertionError(name);
        System.out.println("PASS "+name);
    }
    public static void main(String[] args) {
        Budget b=fresh();
        b.advance(T+10*M);
        check("10 minutes",b.used==10*M && b.blocked() && b.until==T+70*M);
        b.advance(T+70*M-1);
        check("last millisecond",b.blocked());
        b.advance(T+70*M);
        check("end of cooldown",!b.blocked());
        b=fresh();
        for(int i=0;i<120;i++) {
            b.event(T+i*10000,1,true);
            b.event(T+i*10000+5000,2,true);
        }
        check("120 short visits",b.used==10*M && b.blocked());
        b=fresh();
        b.event(T+M,1,false); b.event(T+5*M,1,true); b.advance(T+6*M);
        check("switch apps",b.used==2*M);
        b.event(T+6*M,16,false); b.event(T+9*M,15,false); b.advance(T+10*M);
        check("screen off",b.used==3*M);
        b.event(T+10*M,17,false); b.advance(T+14*M);
        check("keyguard",b.used==3*M);
        b=fresh(); b.advance(T+4*M);
        Properties p=b.save("A",4*M);
        b=Budget.load(p,"B",M,T+31*M,Z); b.advance(T+32*M);
        check("reboot while active",b.used==4*M && !b.active);
        b=Budget.load(p,"A",5*M,T+5*M,Z); b.event(T+4*M+1000,2,true); b.advance(T+5*M);
        check("process restart and replay",b.used==4*M+1000);
        b=fresh(); b.advance(T+10*M);
        b=Budget.load(b.save("A",10*M),"B",M,T+40*M,Z);
        check("reboot during break",b.blocked() && b.until==T+70*M);
        b=fresh();
        for(int i=0;i<6;i++) {
            b.sample(true,true,true); b.advance(b.cursor+10*M);
            if(i<5) b.advance(b.cursor+60*M);
        }
        b.advance(T+1439*M);
        check("six sessions",b.used==60*M && b.blocked());
        b.advance(T+1440*M);
        check("midnight",!b.blocked() && b.used==0);
        b=new Budget(T+1435*M,Z); b.sample(true,true,true); b.advance(T+1443*M);
        check("active across midnight",b.used==3*M);
        b=fresh(); b.advance(T+10*M); b.rebase(T+20*M,Z,10*M);
        check("clock shift",b.until==T+80*M);
        b.rebase(T+20*M,ZoneId.of("America/New_York"),0);
        check("zone and local date change",b.used==0 && !b.blocked());
        b=fresh(); b.sample(false,true,true); b.advance(T+600*M);
        check("no TikTok foreground",!b.blocked() && b.used==0);
        p.setProperty("used","-1");
        try {Budget.load(p,"B",1,T,Z);throw new AssertionError();}
        catch(IllegalArgumentException ok){check("corrupt state rejected",true);}
    }
}
