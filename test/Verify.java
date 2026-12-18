import java.nio.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
public class Verify {
    static Map<String,byte[]> read(byte[] bytes)throws Exception{
        Map<String,byte[]> m=new HashMap<>();
        try(ZipInputStream in=new ZipInputStream(new java.io.ByteArrayInputStream(bytes))){
            ZipEntry e;
            while((e=in.getNextEntry())!=null)
                if(m.put(e.getName(),in.readAllBytes())!=null)throw new AssertionError();
        }
        return m;
    }
    static void require(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception {
        Map<String,byte[]> m=read(Files.readAllBytes(Paths.get(args[0])));
        require(m.keySet().equals(Set.of("module.prop","skip_mount","boot-completed.sh","common.sh",
                "customize.sh","uninstall.sh","emergency.sh","detox.jar")));
        for(String k:m.keySet()) if(k.endsWith(".sh")){
            String s=new String(m.get(k),StandardCharsets.UTF_8);
            require(s.startsWith("#!/system/bin/sh\n") && !s.contains("\r"));
        }
        require(Arrays.equals(m.get("detox.jar"),Files.readAllBytes(Paths.get(args[1]))));
        Map<String,byte[]> jar=read(m.get("detox.jar"));
        require(jar.size()==1);
        byte[] d=jar.get("classes.dex");
        ByteBuffer b=ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        require(new String(d,0,8,StandardCharsets.US_ASCII).equals("dex\n039\0") && b.getInt(32)==d.length);
        Adler32 crc=new Adler32();crc.update(d,12,d.length-12);
        require((int)crc.getValue()==b.getInt(8));
        MessageDigest sha=MessageDigest.getInstance("SHA-1");sha.update(d,32,d.length-32);
        require(Arrays.equals(sha.digest(),Arrays.copyOfRange(d,12,32)));
        Set<String> names=new TreeSet<>();
        for(int i=0;i<b.getInt(96);i++){
            int type=b.getInt(b.getInt(100)+32*i);
            int str=b.getInt(b.getInt(68)+4*type);
            int pos=b.getInt(b.getInt(60)+4*str);
            int n=d[pos++]&255;
            String name=new String(d,pos,n,StandardCharsets.US_ASCII);
            require(name.startsWith("Ldetox/") && !name.contains("Test"));
            names.add(name);
        }
        require(names.containsAll(Set.of("Ldetox/Main;","Ldetox/Budget;","Ldetox/Gate;")));
        System.out.println("PASS ZIP + DEX "+names);
    }
}
