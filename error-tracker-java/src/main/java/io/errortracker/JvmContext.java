package io.errortracker;

public class JvmContext {

    private long memoryUsedBytes;
    private long memoryTotalBytes;
    private int activeThreads;

    public static JvmContext capture() {
        Runtime runtime = Runtime.getRuntime();
        JvmContext ctx = new JvmContext();
        ctx.memoryUsedBytes = runtime.totalMemory() - runtime.freeMemory();
        ctx.memoryTotalBytes = runtime.totalMemory();
        ctx.activeThreads = Thread.activeCount();
        return ctx;
    }

    public long getMemoryUsedBytes() { return memoryUsedBytes; }
    public long getMemoryTotalBytes() { return memoryTotalBytes; }
    public int getActiveThreads() { return activeThreads; }
}
