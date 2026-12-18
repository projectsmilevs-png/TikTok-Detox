package detox;
import java.io.*;
import java.nio.file.*;
public class GateTest extends Gate {
    boolean present, locked, refuse, fail, stop;
    int calls, closed;
    GateTest(File file){super(file);}
    boolean installed(){return present;}
    boolean suspended(){return locked;}
    boolean stopping(){return stop;}
    void suspend(boolean value) throws IOException {
        calls++;
        if(fail) throw new IOException("mock Binder failure");
        if(!refuse) locked=value;
    }
    void closeApp(){closed++;}
    public static void main(String[] args) throws Exception {
        File f=Paths.get(args[0],"mock-owned").toFile();
        GateTest g=new GateTest(f);
        g.apply(true);
        BudgetTest.check("package absent",g.calls==0 && !f.exists());
        g.present=g.locked=true; g.apply(true); g.apply(false);
        BudgetTest.check("existing restriction preserved",g.calls==0 && g.locked && !f.exists());
        g.locked=false; g.refuse=true;
        try {g.apply(true);throw new AssertionError();}catch(IOException expected){}
        BudgetTest.check("PM refused",!f.exists() && g.closed==0);
        g.refuse=false; g.apply(true);g.apply(true);
        BudgetTest.check("suspend once and close",f.exists() && g.closed==1 && g.calls==2);
        g.fail=true;
        try {g.apply(false);throw new AssertionError();}catch(IOException expected){}
        BudgetTest.check("retry after PM error",f.exists() && g.locked);
        g.fail=false;g.apply(false);
        BudgetTest.check("release owned",!g.locked && !f.exists());
        g.stop=true;g.apply(true);
        BudgetTest.check("emergency prevents suspension",!g.locked && !f.exists());
    }
}
