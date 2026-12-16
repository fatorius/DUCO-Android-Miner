package com.fatorius.duinocoinminer.threads;

import com.fatorius.duinocoinminer.algorithms.DUCOS1Hasher;
import com.fatorius.duinocoinminer.infos.MinerInfo;
import com.fatorius.duinocoinminer.tcp.Client;
import com.fatorius.duinocoinminer.tcp.MiningNode;
import com.fatorius.duinocoinminer.tcp.NodeProvider;

import java.io.IOException;

public class MiningThread implements Runnable{
    static{
        System.loadLibrary("ducohasher");
    }

    public final static String MINING_THREAD_NAME_ID = "duinocoin_mining_thread";

    private static final String SEPARATOR = ",";
    private static final String NO_MINING_KEY = "None";

    /** Wait after the node answers a job request with a message instead of a job. */
    private static final long NODE_MESSAGE_DELAY_MS = 3_000;
    /** Wait before reconnecting after a connection error. */
    private static final long RECONNECT_DELAY_MS = 10_000;
    /** Connection failures in a row, without a job in between, before asking for a new node. */
    private static final int FAILURES_BEFORE_NEW_NODE = 3;

    final NodeProvider nodeProvider;

    /** Connection failures in a row on {@link #lastNode}. */
    int consecutiveFailures = 0;
    MiningNode lastNode;

    final int threadNo;

    final String jobRequest;
    final String shareSuffix;

    final DUCOS1Hasher hasher;

    final float miningEfficiency;

    final ServiceCommunicationMethods service;

    public MiningThread(NodeProvider nodeProvider, String username, String miningKey, String difficulty, int minerId, float miningEfficiency, int threadNo, ServiceCommunicationMethods service) {
        this.nodeProvider = nodeProvider;
        this.miningEfficiency = miningEfficiency;
        this.service = service;
        this.threadNo = threadNo;

        String key = (miningKey == null || miningKey.isEmpty()) ? NO_MINING_KEY : miningKey;

        // JOB,<username>,<difficulty tier>,<mining key>
        jobRequest = "JOB" + SEPARATOR + username + SEPARATOR + MinerInfo.sanitizeDifficulty(difficulty) + SEPARATOR + key;

        // <nonce>,<hashrate>,<software>,<rig identifier>,,<miner id>
        shareSuffix = SEPARATOR + MinerInfo.MINER_SOFTWARE
                + SEPARATOR + MinerInfo.getRigIdentifier()
                + SEPARATOR
                + SEPARATOR + minerId;

        hasher = new DUCOS1Hasher();
    }

    @Override
    public void run() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                // Follows the shared node, so a node another thread switched to is picked up here too.
                MiningNode node = nodeProvider.current();

                if (node != lastNode){
                    consecutiveFailures = 0;
                }
                else if (consecutiveFailures >= FAILURES_BEFORE_NEW_NODE){
                    consecutiveFailures = 0;
                    node = nodeProvider.replace(node);
                }

                lastNode = node;

                mineOn(node);
            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            catch (IOException | RuntimeException e) {
                consecutiveFailures++;
                service.minerMessage(threadNo, "Connection error: " + e.getMessage() + ". Reconnecting in " + (RECONNECT_DELAY_MS / 1000) + "s");
            }

            if (!Thread.currentThread().isInterrupted() && !sleep(RECONNECT_DELAY_MS)){
                return;
            }
        }
    }

    private void mineOn(MiningNode node) throws IOException, InterruptedException {
        try (Client tcpClient = new Client(node.ip, node.port)) {
            if (threadNo == 0){
                service.minerMessage(threadNo, "Connected to " + node.name + ", node version " + tcpClient.getServerVersion());
            }

            mine(tcpClient);
        }
    }

    private void mine(Client tcpClient) throws IOException, InterruptedException {
        while (!Thread.currentThread().isInterrupted()) {
            tcpClient.send(jobRequest);

            String jobResponse = tcpClient.readLine();
            String[] job = jobResponse.split(SEPARATOR);

            int difficulty = parseDifficulty(job);

            if (difficulty <= 0){
                // Not a job: the node sent a message instead (e.g. a wrong mining key).
                service.minerMessage(threadNo, "Node message: " + (job.length > 1 ? job[1] : jobResponse));

                if (!sleep(NODE_MESSAGE_DELAY_MS)){
                    throw new InterruptedException();
                }

                continue;
            }

            // The node is working: a later failure starts a new count.
            consecutiveFailures = 0;

            String lastBlockHash = job[0];
            String expectedHash = job[1];

            int nonce = hasher.mine(lastBlockHash, expectedHash, difficulty, miningEfficiency);

            if (Thread.currentThread().isInterrupted()){
                return;
            }

            // If no nonce was found, send 0,0 like the official miner does, so the node moves on.
            int submittedNonce = hasher.wasLastJobSolved() ? nonce : 0;
            long hashrate = Math.round(hasher.getHashrate());
            float timeElapsed = hasher.getTimeElapsed();

            service.newShareSent();

            tcpClient.send(submittedNonce + SEPARATOR + hashrate + shareSuffix);

            String[] feedback = tcpClient.readLine().split(SEPARATOR, 2);

            switch (feedback[0]) {
                case "GOOD":
                    service.newShareAccepted(threadNo, (int) hashrate, timeElapsed, submittedNonce, false);
                    break;
                case "BLOCK":
                    service.newShareAccepted(threadNo, (int) hashrate, timeElapsed, submittedNonce, true);
                    break;
                case "BAD":
                    service.newShareRejected(threadNo, feedback.length > 1 ? feedback[1] : "no reason given");
                    break;
                default:
                    service.newShareRejected(threadNo, "unexpected reply: " + String.join(SEPARATOR, feedback));
                    break;
            }
        }
    }

    /** Returns the job's difficulty, or -1 if the reply is not a job (last hash, expected hash, difficulty). */
    private static int parseDifficulty(String[] job){
        if (job.length != 3){
            return -1;
        }

        try {
            return Integer.parseInt(job[2].trim());
        }
        catch (NumberFormatException e){
            return -1;
        }
    }

    /** Sleeps for the given time. Returns false, with the interrupt flag set, if the thread was interrupted. */
    private static boolean sleep(long millis){
        try {
            Thread.sleep(millis);
            return true;
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
