package com.fatorius.duinocoinminer.services;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import com.fatorius.duinocoinminer.infos.HardwareStats;
import com.fatorius.duinocoinminer.infos.MinerInfo;
import com.fatorius.duinocoinminer.tcp.MiningNode;

import java.util.Objects;

/** What a mining session runs with. Two configs are equal when they would mine the same way. */
public class MiningConfig {
    public static final String PREFERENCES_NAME = "com.fatorius.duinocoinminer";

    static final String EXTRA_USERNAME = "ducoUsername";
    static final String EXTRA_MINING_KEY = "ducoMiningKey";
    static final String EXTRA_DIFFICULTY = "difficulty";
    static final String EXTRA_THREADS = "numberOfThreads";
    static final String EXTRA_EFFICIENCY = "efficiency";
    static final String EXTRA_NODE_NAME = "poolName";
    static final String EXTRA_NODE_IP = "poolIp";
    static final String EXTRA_NODE_PORT = "poolPort";

    final String username;
    final String miningKey;
    final String difficulty;
    final int threads;
    final float efficiency;

    /** Node to start on, or null to fetch one. Not part of equality: a running session keeps its node. */
    final MiningNode initialNode;

    MiningConfig(String username, String miningKey, String difficulty, int threads, float efficiency, MiningNode initialNode) {
        this.username = username;
        this.miningKey = miningKey == null ? "" : miningKey;
        this.difficulty = MinerInfo.sanitizeDifficulty(difficulty);
        this.threads = HardwareStats.clampMiningThreads(threads);
        this.efficiency = efficiency;
        this.initialNode = initialNode;
    }

    /** Intent that starts mining with these settings. */
    public static Intent startIntent(Context context, String username, String miningKey, String difficulty, int threads, float efficiency, MiningNode node) {
        Intent intent = new Intent(context, MinerBackgroundService.class);

        intent.putExtra(EXTRA_USERNAME, username);
        intent.putExtra(EXTRA_MINING_KEY, miningKey);
        intent.putExtra(EXTRA_DIFFICULTY, difficulty);
        intent.putExtra(EXTRA_THREADS, threads);
        intent.putExtra(EXTRA_EFFICIENCY, efficiency);

        if (node != null) {
            intent.putExtra(EXTRA_NODE_NAME, node.name);
            intent.putExtra(EXTRA_NODE_IP, node.ip);
            intent.putExtra(EXTRA_NODE_PORT, node.port);
        }

        return intent;
    }

    /** Settings sent by the app, or null if the intent carries none. */
    static MiningConfig fromIntent(Intent intent) {
        if (intent == null || intent.getStringExtra(EXTRA_USERNAME) == null) {
            return null;
        }

        MiningNode node = null;
        String ip = intent.getStringExtra(EXTRA_NODE_IP);

        if (ip != null) {
            node = new MiningNode(intent.getStringExtra(EXTRA_NODE_NAME), ip, intent.getIntExtra(EXTRA_NODE_PORT, 0));
        }

        return new MiningConfig(
                intent.getStringExtra(EXTRA_USERNAME),
                intent.getStringExtra(EXTRA_MINING_KEY),
                intent.getStringExtra(EXTRA_DIFFICULTY),
                intent.getIntExtra(EXTRA_THREADS, 1),
                intent.getFloatExtra(EXTRA_EFFICIENCY, 0f),
                node
        );
    }

    /** Settings the user saved, for when Android restarts the service on its own; null if mining was stopped. */
    static MiningConfig fromPreferences(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);

        if (!preferences.getBoolean("isThereDataSaved", false)) {
            return null;
        }

        return new MiningConfig(
                preferences.getString("username_value", ""),
                preferences.getString("mining_key_value", ""),
                preferences.getString("difficulty_value", MinerInfo.DIFFICULTY_LOW),
                preferences.getInt("threads_value", 1),
                MinerInfo.efficiencyForIntensity(preferences.getInt("mining_intensity_value", 0)),
                null
        );
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MiningConfig)) return false;

        MiningConfig other = (MiningConfig) o;

        return threads == other.threads
                && Float.compare(efficiency, other.efficiency) == 0
                && Objects.equals(username, other.username)
                && Objects.equals(miningKey, other.miningKey)
                && Objects.equals(difficulty, other.difficulty);
    }

    @Override
    public int hashCode() {
        return Objects.hash(username, miningKey, difficulty, threads, efficiency);
    }
}
