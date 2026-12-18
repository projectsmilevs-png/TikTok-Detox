package detox;

import java.io.*;
import java.nio.file.Files;

/** The marker survives daemon failure between the PM call and its verification. */
abstract class Gate {
    private final File marker;
    Gate(File marker){ this.marker=marker; }
    abstract boolean installed() throws Exception;
    abstract boolean suspended() throws Exception;
    abstract boolean stopping();
    abstract void suspend(boolean value) throws Exception;
    abstract void closeApp() throws Exception;

    final void apply(boolean lock) throws Exception {
        if(!lock && !marker.exists()) return;
        if(!installed()) { Files.deleteIfExists(marker.toPath()); return; }
        if(lock) {
            if(suspended() || stopping()) return;
            marker.createNewFile();
            if(stopping()) return;
            suspend(true);
            if(!suspended()) {
                Files.deleteIfExists(marker.toPath());
                throw new IOException("PM refused suspend");
            }
            closeApp();
        } else {
            suspend(false);
            if(suspended()) throw new IOException("still suspended");
            Files.deleteIfExists(marker.toPath());
        }
    }
}
