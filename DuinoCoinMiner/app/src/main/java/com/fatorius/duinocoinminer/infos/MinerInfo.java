package com.fatorius.duinocoinminer.infos;

import android.os.Build;

public class MinerInfo {
    public static final String MINER_NAME = "Fatorius Android Miner";
    public static final String MINER_VERSION = "1.2";

    /** Software name and version sent with every share, like "Official PC Miner 4.3". */
    public static final String MINER_SOFTWARE = MINER_NAME + " " + MINER_VERSION;

    /** Difficulty tiers the official PC miner offers that suit a phone. */
    public static final String DIFFICULTY_LOW = "LOW";
    public static final String DIFFICULTY_MEDIUM = "MEDIUM";

    /** Upper bound (inclusive) of the random ID that groups this session's threads in the wallet. */
    public static final int MAX_MINER_ID = 2811;

    /** Rig identifier sent with each share: the device model, made safe for the comma-separated protocol. */
    public static String getRigIdentifier(){
        String model = Build.MODEL == null ? "" : Build.MODEL;
        String identifier = model.replaceAll("[,\\r\\n]", " ").trim();

        return identifier.isEmpty() ? "Android" : identifier;
    }

    public static String sanitizeDifficulty(String difficulty){
        return DIFFICULTY_MEDIUM.equals(difficulty) ? DIFFICULTY_MEDIUM : DIFFICULTY_LOW;
    }
}
