package com.fatorius.duinocoinminer.infos;

public class HardwareStats {
    static {
        System.loadLibrary("cpuinfo");
    }

    /** Same thread cap as the official PC miner. */
    private static final int MAX_THREADS = 16;

    public static native int getNumberOfCPUCores();

    /** Most threads the miner may run: one per CPU core, at most 16. */
    public static int getMaxMiningThreads(){
        int cores = getNumberOfCPUCores();

        if (cores < 1){
            cores = Runtime.getRuntime().availableProcessors();
        }

        return Math.max(1, Math.min(cores, MAX_THREADS));
    }

    /** Keeps a requested thread count between 1 and {@link #getMaxMiningThreads()}. */
    public static int clampMiningThreads(int requested){
        return Math.max(1, Math.min(requested, getMaxMiningThreads()));
    }
}
