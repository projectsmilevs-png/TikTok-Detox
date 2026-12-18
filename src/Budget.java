package detox;

import java.time.*;
import java.util.Properties;

/** All intervals are half-open. Only the handler thread mutates this object. */
final class Budget {
    static final long SESSION=600_000, BREAK=3_600_000, DAY=6*SESSION;
    long cursor, used, until;
    boolean active, screen=true, unlocked=true, target;
    ZoneId zone;
    Budget(long now, ZoneId z) { cursor=now; zone=z; }
    LocalDate date(long t) { return Instant.ofEpochMilli(t).atZone(zone).toLocalDate(); }
    long midnight() { return date(cursor).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(); }
    boolean blocked() { return used>=DAY || until>cursor; }
    long remaining() { return SESSION-used%SESSION; }
    void sample(boolean top, boolean interactive, boolean free) {
        target=top; screen=interactive; unlocked=free; refresh();
    }
    void refresh() { active=target && screen && unlocked && !blocked(); }
    void advance(long end) {
        if(end<=cursor) return;
        while(cursor<end) {
            long reset=midnight(), stop=Math.min(end,reset);
            if(active) {
                long part=Math.min(stop-cursor,remaining());
                used+=part;
                if(used%SESSION==0) {
                    until=used==DAY ? reset : Math.min(reset,cursor+part+BREAK);
                    active=target=false;
                }
            }
            cursor=stop;
            if(cursor==reset) { used=until=0; refresh(); }
            if(until<=cursor) until=0;
        }
    }
    void event(long time,int type,boolean tik) {
        if(time<cursor) return;
        advance(time);
        // UsageEvents.Event constants, kept Android-independent for host tests.
        switch(type) {
            case 1: target=tik; break; // ACTIVITY_RESUMED
            case 2: if(tik) target=false; break; // ACTIVITY_PAUSED
            case 15: screen=true; break;
            case 16: screen=false; break;
            case 17: unlocked=false; break;
            case 18: unlocked=true; break;
            case 26: target=false; break; // DEVICE_SHUTDOWN
            default: return;
        }
        refresh();
    }
    void rebase(long now,ZoneId z,long delta) {
        LocalDate old=date(cursor);
        zone=z;
        cursor=now;
        if(!old.equals(date(now))) used=until=0;
        else if(used==DAY) until=midnight();
        else if(until!=0) until=Math.min(midnight(),until+delta);
        if(until<=now) until=0;
        refresh();
    }
    Properties save(String boot,long elapsed) {
        Properties p=new Properties();
        p.setProperty("boot",boot); p.setProperty("elapsed",""+elapsed);
        p.setProperty("cursor",""+cursor); p.setProperty("used",""+used);
        p.setProperty("until",""+until); p.setProperty("zone",zone.getId());
        p.setProperty("top",""+target); p.setProperty("screen",""+screen);
        p.setProperty("free",""+unlocked);
        return p;
    }
    static Budget load(Properties p,String boot,long elapsed,long now,ZoneId z) {
        long t=Long.parseLong(p.getProperty("cursor"));
        Budget b=new Budget(t,ZoneId.of(p.getProperty("zone")));
        b.used=Long.parseLong(p.getProperty("used"));
        b.until=Long.parseLong(p.getProperty("until"));
        if(b.used<0 || b.used>DAY || t<0 || b.until<0 || b.until>b.midnight())
            throw new IllegalArgumentException("invalid state");
        long dt=elapsed-Long.parseLong(p.getProperty("elapsed"));
        if(!boot.equals(p.getProperty("boot")) || dt<0) {
            b.rebase(now,z,0); // no charge for powered-off time
        } else {
            b.sample(Boolean.parseBoolean(p.getProperty("top")),
                     Boolean.parseBoolean(p.getProperty("screen")),
                     Boolean.parseBoolean(p.getProperty("free")));
            long shift=now-t-dt;
            if(Math.abs(shift)>2000 || !z.equals(b.zone)) {
                b.advance(t+dt);
                b.rebase(now,z,shift);
            }
        }
        return b;
    }
}
