package com.fatorius.duinocoinminer.services;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.content.Intent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.fatorius.duinocoinminer.infos.HardwareStats;
import com.fatorius.duinocoinminer.tcp.MiningNode;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class MiningConfigTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final MiningNode node = new MiningNode("node-1", "10.0.0.1", 5089);

    @Test
    public void settingsSurviveTheStartIntent() {
        MiningConfig config = MiningConfig.fromIntent(MiningConfig.startIntent(context, "alice", "key", "MEDIUM", 1, 0.8f, node));

        assertEquals("alice", config.username);
        assertEquals("key", config.miningKey);
        assertEquals("MEDIUM", config.difficulty);
        assertEquals(1, config.threads);
        assertEquals(0.8f, config.efficiency, 0f);
        assertEquals("node-1", config.initialNode.name);
        assertEquals(5089, config.initialNode.port);
    }

    @Test
    public void sameSettingsOnAnotherNodeAreTheSameSession() {
        MiningConfig a = MiningConfig.fromIntent(MiningConfig.startIntent(context, "alice", "", "LOW", 1, 0f, node));
        MiningConfig b = MiningConfig.fromIntent(MiningConfig.startIntent(context, "alice", "", "LOW", 1, 0f, new MiningNode("node-2", "10.0.0.2", 6000)));

        assertEquals(a, b);
    }

    @Test
    public void changedSettingsAreANewSession() {
        MiningConfig a = MiningConfig.fromIntent(MiningConfig.startIntent(context, "alice", "", "LOW", 1, 0f, node));

        assertNotEquals(a, MiningConfig.fromIntent(MiningConfig.startIntent(context, "bob", "", "LOW", 1, 0f, node)));
        assertNotEquals(a, MiningConfig.fromIntent(MiningConfig.startIntent(context, "alice", "", "MEDIUM", 1, 0f, node)));
        assertNotEquals(a, MiningConfig.fromIntent(MiningConfig.startIntent(context, "alice", "", "LOW", 1, 3f, node)));
    }

    @Test
    public void threadCountIsCapped() {
        MiningConfig config = MiningConfig.fromIntent(MiningConfig.startIntent(context, "alice", "", "LOW", 500, 0f, node));

        assertEquals(HardwareStats.getMaxMiningThreads(), config.threads);
    }

    @Test
    public void intentWithoutSettingsIsIgnored() {
        assertNull(MiningConfig.fromIntent(null));
        assertNull(MiningConfig.fromIntent(new Intent(context, MinerBackgroundService.class)));
    }
}
