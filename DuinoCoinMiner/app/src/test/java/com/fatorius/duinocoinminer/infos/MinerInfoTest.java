package com.fatorius.duinocoinminer.infos;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MinerInfoTest {
    @Test
    public void softwareNameHasNameAndVersionWithoutSeparators() {
        assertEquals("Fatorius Android Miner 1.2", MinerInfo.MINER_SOFTWARE);
    }

    @Test
    public void intensityMapsToTheOfficialPcMinerPauses() {
        assertEquals(0f, MinerInfo.efficiencyForIntensity(100), 0f);
        assertEquals(0f, MinerInfo.efficiencyForIntensity(99), 0f);
        assertEquals(0.005f, MinerInfo.efficiencyForIntensity(98), 0f);
        assertEquals(0.005f, MinerInfo.efficiencyForIntensity(90), 0f);
        assertEquals(0.1f, MinerInfo.efficiencyForIntensity(89), 0f);
        assertEquals(0.1f, MinerInfo.efficiencyForIntensity(70), 0f);
        assertEquals(0.8f, MinerInfo.efficiencyForIntensity(69), 0f);
        assertEquals(0.8f, MinerInfo.efficiencyForIntensity(50), 0f);
        assertEquals(1.8f, MinerInfo.efficiencyForIntensity(49), 0f);
        assertEquals(1.8f, MinerInfo.efficiencyForIntensity(30), 0f);
        assertEquals(3.0f, MinerInfo.efficiencyForIntensity(29), 0f);
        assertEquals(3.0f, MinerInfo.efficiencyForIntensity(0), 0f);
    }

    @Test
    public void onlyLowAndMediumDifficultiesAreSent() {
        assertEquals("LOW", MinerInfo.sanitizeDifficulty("LOW"));
        assertEquals("MEDIUM", MinerInfo.sanitizeDifficulty("MEDIUM"));
        assertEquals("LOW", MinerInfo.sanitizeDifficulty(null));
        assertEquals("LOW", MinerInfo.sanitizeDifficulty("EXTREME"));
        assertEquals("LOW", MinerInfo.sanitizeDifficulty("medium"));
    }
}
