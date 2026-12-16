package com.fatorius.duinocoinminer.algorithms;

public class DUCOS1Hasher {
    private static final double NANOS_PER_SECOND = 1_000_000_000.0;

    private boolean lastJobSolved;
    private double lastElapsedSeconds;
    private double lastHashrate;

    public DUCOS1Hasher(){
    }

    /**
     * Solves a DUCO-S1 job.
     *
     * @return the nonce that solves the job, or -1 if none was found
     */
    public int mine(String lastHash, String expectedHash, int difficulty, float efficiency){
        // nanoTime is monotonic and has nanosecond resolution, so the measured time stays
        // accurate however long the device has been running.
        long startNanos = System.nanoTime();
        int nonce = findNonce(lastHash, expectedHash, difficulty, efficiency);
        long elapsedNanos = System.nanoTime() - startNanos;

        lastJobSolved = nonce >= 0;
        lastElapsedSeconds = elapsedNanos / NANOS_PER_SECOND;

        // Same formula as the official miners: nonce / elapsed time. Report 0 instead of an
        // infinite or meaningless value when nothing was found or no time was measured.
        if (lastJobSolved && elapsedNanos > 0){
            lastHashrate = nonce * NANOS_PER_SECOND / elapsedNanos;
        }
        else {
            lastHashrate = 0;
        }

        return nonce;
    }

    public native int findNonce(String lastHash, String expectedHash, int difficulty, float efficiency);

    public boolean wasLastJobSolved(){
        return lastJobSolved;
    }

    public float getTimeElapsed(){
        return (float) lastElapsedSeconds;
    }

    public double getHashrate(){
        return lastHashrate;
    }
}
