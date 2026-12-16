package com.fatorius.duinocoinminer.tcp;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ClientTest {
    @Test
    public void miningKeyIsHiddenFromTheLog() {
        assertEquals("JOB,alice,LOW,<mining key hidden>", Client.hideMiningKey("JOB,alice,LOW,secret"));
    }

    @Test
    public void jobWithoutKeyIsLoggedAsIs() {
        assertEquals("JOB,alice,LOW,None", Client.hideMiningKey("JOB,alice,LOW,None"));
        assertEquals("JOB,alice,LOW,", Client.hideMiningKey("JOB,alice,LOW,"));
    }

    @Test
    public void otherLinesAreLoggedAsIs() {
        String share = "1234,150000,Fatorius Android Miner 1.2,Pixel 7,,42";
        assertEquals(share, Client.hideMiningKey(share));
    }
}
