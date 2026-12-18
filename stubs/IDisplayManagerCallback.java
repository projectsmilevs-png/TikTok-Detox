package android.hardware.display;
public interface IDisplayManagerCallback extends android.os.IInterface {
    void onDisplayEvent(int displayId,int event);
    void onTopologyChanged(DisplayTopology topology);
    abstract class Stub extends android.os.Binder implements IDisplayManagerCallback {
        public android.os.IBinder asBinder(){return this;}
    }
}
