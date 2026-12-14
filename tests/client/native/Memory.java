package check;

/** Test-only counters for the alternating-window regression. */
public final class Memory {
    static {
        System.load(System.getProperty("metalfx.memoryProbe"));
    }

    private static native long[] bytes();

    public static void sample(int tick, int pairs, int displayed) {
        System.gc();
        long[] counters = bytes();
        var heap = Runtime.getRuntime();
        long mib = 1024 * 1024;
        System.out.printf("PROBE MEMORY tick=%d footprintMiB=%d metalMiB=%d heapMiB=%d committedMiB=%d pairs=%d displayed=%d%n",
                tick, counters[0] / mib, counters[1] / mib, (heap.totalMemory() - heap.freeMemory()) / mib,
                heap.totalMemory() / mib, pairs, displayed);
    }
}
