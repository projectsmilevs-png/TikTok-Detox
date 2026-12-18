package android.app;
// Compile only. Actual superclass is supplied by the Android boot class path.
public abstract class TaskStackListener extends android.os.Binder {
    public void onTaskStackChanged() {}
    public void onTaskMovedToFront(ActivityManager.RunningTaskInfo info) {}
}
