package com.fatorius.duinocoinminer.algorithms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RunWith(AndroidJUnit4.class)
public class DUCOS1HasherTest {
    private static final String LAST_HASH = "0fb7cbc5e5c6d3e9a9b40e1f37c1a59c5ee0e48a";

    @BeforeClass
    public static void loadNativeHasher() {
        System.loadLibrary("ducohasher");
    }

    static String sha1Hex(String text) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-1").digest(text.getBytes(StandardCharsets.US_ASCII));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }

    @Test
    public void findsTheNonceAndReportsAPlausibleHashrate() throws Exception {
        DUCOS1Hasher hasher = new DUCOS1Hasher();

        int nonce = hasher.mine(LAST_HASH, sha1Hex(LAST_HASH + "73451"), 1000, 0f);

        assertEquals(73451, nonce);
        assertTrue(hasher.wasLastJobSolved());

        double hashrate = hasher.getHashrate();
        assertTrue("hashrate must be finite and positive: " + hashrate, hashrate > 0 && !Double.isInfinite(hashrate));
        assertEquals(nonce / hasher.getTimeElapsed(), hashrate, hashrate * 0.01);
    }

    @Test
    public void nonceZeroIsAValidAnswer() throws Exception {
        DUCOS1Hasher hasher = new DUCOS1Hasher();

        assertEquals(0, hasher.mine(LAST_HASH, sha1Hex(LAST_HASH + "0"), 10, 0f));
        assertTrue(hasher.wasLastJobSolved());
    }

    @Test
    public void searchesUpTo100TimesTheDifficultyInclusive() throws Exception {
        DUCOS1Hasher hasher = new DUCOS1Hasher();

        assertEquals(1000, hasher.mine(LAST_HASH, sha1Hex(LAST_HASH + "1000"), 10, 0f));
        assertEquals(-1, hasher.mine(LAST_HASH, sha1Hex(LAST_HASH + "1001"), 10, 0f));
    }

    @Test
    public void unsolvedJobReportsZeroHashrate() throws Exception {
        DUCOS1Hasher hasher = new DUCOS1Hasher();

        assertEquals(-1, hasher.mine(LAST_HASH, sha1Hex("something else"), 50, 0f));
        assertFalse(hasher.wasLastJobSolved());
        assertEquals(0.0, hasher.getHashrate(), 0.0);
    }

    @Test
    public void lowIntensityPausesWhileHashing() throws Exception {
        DUCOS1Hasher hasher = new DUCOS1Hasher();
        String unsolvable = sha1Hex("unsolvable");

        hasher.mine(LAST_HASH, unsolvable, 1000, 0f);
        float fullSpeed = hasher.getTimeElapsed();

        // 100,001 nonces: 21 pauses of 3/100 s each, so at least about 0.6 s more.
        hasher.mine(LAST_HASH, unsolvable, 1000, 3.0f);
        float throttled = hasher.getTimeElapsed();

        assertTrue("throttled " + throttled + "s vs full speed " + fullSpeed + "s", throttled - fullSpeed > 0.5f);
    }
}
