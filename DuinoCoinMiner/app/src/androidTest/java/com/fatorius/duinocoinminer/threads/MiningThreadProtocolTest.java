package com.fatorius.duinocoinminer.threads;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.fatorius.duinocoinminer.infos.MinerInfo;
import com.fatorius.duinocoinminer.tcp.MiningNode;
import com.fatorius.duinocoinminer.tcp.NodeProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Drives a real MiningThread against a scripted node and checks every line it sends. */
@RunWith(AndroidJUnit4.class)
public class MiningThreadProtocolTest {
    private static final int MINER_ID = 1234;

    private FakeNode node;
    private Thread minerThread;
    private final BlockingQueue<String> events = new LinkedBlockingQueue<>();

    /** Records what the miner reports to the service, as short strings. */
    private final ServiceCommunicationMethods recorder = new ServiceCommunicationMethods() {
        @Override public void newShareSent() { }
        @Override public void newShareAccepted(int threadNo, int hashrate, float timeElapsed, int nonce, boolean isBlock) {
            events.add((isBlock ? "block:" : "accepted:") + nonce);
        }
        @Override public void newShareRejected(int threadNo, String reason) { events.add("rejected:" + reason); }
        @Override public void minerMessage(int threadNo, String message) { events.add("message:" + message); }
    };

    @Before
    public void startNode() throws Exception {
        node = new FakeNode();
    }

    @After
    public void stopEverything() throws Exception {
        if (minerThread != null) {
            minerThread.interrupt();
        }
        node.close();
        if (minerThread != null) {
            minerThread.join(15_000);
        }
    }

    private void startMiner(String miningKey, String difficulty) {
        NodeProvider provider = new NodeProvider(new MiningNode("test node", "127.0.0.1", node.port()), new NodeProvider.Listener() {
            @Override public void onNodeChanged(MiningNode n) { }
            @Override public void onNodeListError(String message) { }
        });

        minerThread = new Thread(new MiningThread(provider, "tester", miningKey, difficulty, MINER_ID, 0f, 1, recorder));
        minerThread.start();
    }

    /** Next reported event, skipping connection notices. */
    private String nextEvent() throws InterruptedException {
        while (true) {
            String event = events.poll(20, TimeUnit.SECONDS);
            assertNotNull("timed out waiting for the miner", event);
            if (!event.startsWith("message:Connected")) {
                return event;
            }
        }
    }

    @Test
    public void jobRequestAndShareFollowTheCurrentProtocol() throws Exception {
        startMiner("", "MEDIUM");
        node.acceptMiner();

        assertEquals("JOB,tester,MEDIUM,None", node.readLine());

        node.sendJob(4321, 100);
        String[] share = node.readLine().split(",", -1);

        assertEquals("share must have 6 fields", 6, share.length);
        assertEquals("4321", share[0]);
        assertTrue("hashrate must be a whole number: " + share[1], share[1].matches("\\d+"));
        assertEquals(MinerInfo.MINER_SOFTWARE, share[2]);
        assertEquals(MinerInfo.getRigIdentifier(), share[3]);
        assertEquals("", share[4]);
        assertEquals(String.valueOf(MINER_ID), share[5]);

        node.send("GOOD");
        assertEquals("accepted:4321", nextEvent());

        // The miner asks for the next job straight away.
        assertEquals("JOB,tester,MEDIUM,None", node.readLine());
    }

    @Test
    public void miningKeyIsSentWithTheJobRequest() throws Exception {
        startMiner("secret", "LOW");
        node.acceptMiner();

        assertEquals("JOB,tester,LOW,secret", node.readLine());
    }

    @Test
    public void blockAndBadRepliesAreReported() throws Exception {
        startMiner("", "LOW");
        node.acceptMiner();

        node.readLine();
        node.sendJob(10, 10);
        node.readLine();
        node.send("BLOCK");
        assertEquals("block:10", nextEvent());

        node.readLine();
        node.sendJob(20, 10);
        node.readLine();
        node.send("BAD,Too low difficulty");
        assertEquals("rejected:Too low difficulty", nextEvent());
    }

    @Test
    public void nodeMessageIsShownAndTheJobRequestRetried() throws Exception {
        startMiner("", "LOW");
        node.acceptMiner();

        node.readLine();
        long sentAt = System.nanoTime();
        node.send("NO,Too many workers");

        assertEquals("message:Node message: Too many workers", nextEvent());
        assertEquals("JOB,tester,LOW,None", node.readLine());

        long waitedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - sentAt);
        assertTrue("retried after " + waitedMs + "ms, expected about 3s", waitedMs >= 2_500);
    }

    @Test
    public void reconnectsAfterTheNodeDropsTheConnection() throws Exception {
        startMiner("", "LOW");
        node.acceptMiner();
        node.readLine();

        node.dropMiner();
        assertTrue(nextEvent().startsWith("message:Connection error"));

        // The miner waits 10 s, then connects again and asks for a job.
        node.acceptMiner();
        assertEquals("JOB,tester,LOW,None", node.readLine());
    }
}
