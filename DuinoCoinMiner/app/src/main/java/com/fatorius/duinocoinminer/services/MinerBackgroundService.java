package com.fatorius.duinocoinminer.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.fatorius.duinocoinminer.R;
import com.fatorius.duinocoinminer.activities.MiningActivity;
import com.fatorius.duinocoinminer.activities.ServiceNotificationActivity;
import com.fatorius.duinocoinminer.infos.MinerInfo;
import com.fatorius.duinocoinminer.tcp.MiningNode;
import com.fatorius.duinocoinminer.tcp.NodeProvider;
import com.fatorius.duinocoinminer.threads.MiningThread;
import com.fatorius.duinocoinminer.threads.ServiceCommunicationMethods;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class MinerBackgroundService extends Service {
    public static final String ACTION_STOP_BACKGROUND_MINING = "com.fatorius.duinocoinminer.STOP_BACKGROUND_MINING";

    /** threadNo sent with messages that concern the whole session rather than one thread. */
    public static final int SESSION_MESSAGE = -1;

    private static final int NOTIFICATION_INTERVAL = 30_000;
    private static final int NOTIFICATION_ID = 1;
    private static final String NOTIFICATION_CHANNEL = "duinoCoinAndroidMinerChannel";

    private PowerManager.WakeLock wakeLock;

    /** The running mining session, or null. Only touched on the main thread. */
    private Session session;

    NotificationChannel channel;
    PendingIntent pendingIntent;

    @Override
    public void onCreate(){
        super.onCreate();

        channel = new NotificationChannel(
                NOTIFICATION_CHANNEL,
                "MinerServicesNotification",
                NotificationManager.IMPORTANCE_MIN
        );

        getSystemService(NotificationManager.class).createNotificationChannel(channel);

        Intent notificationIntent = new Intent(this, ServiceNotificationActivity.class);
        pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP_BACKGROUND_MINING.equals(intent.getAction())) {
            stopSession();

            stopForeground(true);
            stopSelf();

            return START_NOT_STICKY;
        }

        // A null intent means Android restarted the service after killing it: resume with the saved settings.
        MiningConfig config = MiningConfig.fromIntent(intent);
        if (config == null) {
            config = MiningConfig.fromPreferences(this);
        }

        if (config == null) {
            // Nothing to mine with (mining was stopped): don't come back.
            stopSelf();
            return START_NOT_STICKY;
        }

        int type = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R){
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
        }

        startForeground(NOTIFICATION_ID, buildNotification("The Miner is running in the background"), type);

        if (session != null && session.config.equals(config) && session.isAlive()) {
            // The mining screen was opened again with the same settings: keep the running session
            // instead of starting a second set of threads, and tell the new screen where it mines.
            session.announceNode();
            return START_STICKY;
        }

        PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DuinoCoinMiner::MinerServiceWaveLock");
        wakeLock.acquire();

        stopSession();
        session = new Session(config);
        session.start();

        if (wakeLock.isHeld()) {
            wakeLock.release();
        }

        return START_STICKY;
    }

    private void stopSession() {
        if (session != null) {
            session.stop();
            session = null;
        }

        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        stopSession();
    }

    @Override
    public IBinder onBind(Intent intent) {
        // TODO: Return the communication channel to the service.
        throw new UnsupportedOperationException("Not yet implemented");
    }

    private Notification buildNotification(String text) {
        return new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL)
                .setContentTitle("Duino Coin Android Miner")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentIntent(pendingIntent)
                .addAction(R.drawable.ic_launcher_foreground, "Stop mining", pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setTicker("The Miner is running")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private void broadcastMessage(int threadNo, String message, String nodeName) {
        Intent intent = new Intent(MiningActivity.COMMUNICATION_ACTION);

        intent.putExtra("threadNo", threadNo);
        intent.putExtra("message", message);

        if (nodeName != null) {
            intent.putExtra("nodeName", nodeName);
        }

        sendBroadcast(intent);
    }

    /**
     * One run of mining threads with one config. Threads of a stopped session can still finish their
     * current job; their reports are ignored so they don't mix with the next session's.
     */
    private class Session implements ServiceCommunicationMethods, NodeProvider.Listener {
        final MiningConfig config;
        final NodeProvider nodeProvider;
        final List<Thread> threads = new ArrayList<>();

        volatile boolean stopped = false;
        volatile MiningNode node;

        int sentShares = 0;
        int acceptedShares = 0;
        long lastNotificationSent = 0;

        Session(MiningConfig config) {
            this.config = config;
            this.node = config.initialNode;
            this.nodeProvider = new NodeProvider(config.initialNode, this);
        }

        void start() {
            // One random ID shared by every thread of this session, so the wallet groups them as one miner.
            int minerId = new Random().nextInt(MinerInfo.MAX_MINER_ID + 1);

            for (int t = 0; t < config.threads; t++){
                Thread miningThread = new Thread(
                        new MiningThread(nodeProvider, config.username, config.miningKey, config.difficulty, minerId, config.efficiency, t, this),
                        MiningThread.MINING_THREAD_NAME_ID
                );

                threads.add(miningThread);
                miningThread.start();
            }

            announceNode();
        }

        void stop() {
            stopped = true;

            for (Thread thread : threads) {
                thread.interrupt();
            }
        }

        boolean isAlive() {
            for (Thread thread : threads) {
                if (thread.isAlive()) {
                    return true;
                }
            }

            return false;
        }

        void announceNode() {
            MiningNode current = node;

            if (current != null) {
                broadcastMessage(SESSION_MESSAGE, "Mining on " + current.name, current.name);
            }
        }

        @Override
        public void onNodeChanged(MiningNode newNode) {
            if (stopped) return;

            node = newNode;
            broadcastMessage(SESSION_MESSAGE, "Switched to node " + newNode, newNode.name);
        }

        @Override
        public void onNodeListError(String message) {
            if (stopped) return;

            broadcastMessage(SESSION_MESSAGE, message, null);
        }

        @Override
        public synchronized void newShareSent() {
            if (stopped) return;

            sentShares++;
        }

        @Override
        public void newShareRejected(int threadNo, String reason) {
            minerMessage(threadNo, "Share rejected: " + reason);
        }

        @Override
        public void minerMessage(int threadNo, String message) {
            if (stopped) return;

            broadcastMessage(threadNo, message, null);
        }

        @Override
        public synchronized void newShareAccepted(int threadNo, int hashrate, float timeElapsed, int nonce, boolean isBlock) {
            if (stopped) return;

            acceptedShares++;

            float acceptedPercentage = (((float) acceptedShares / (float) sentShares)) * 10000;
            acceptedPercentage = Math.round(acceptedPercentage) / 100.0f;

            Intent intent = new Intent(MiningActivity.COMMUNICATION_ACTION);

            intent.putExtra("threadNo", threadNo);
            intent.putExtra("hashrate", hashrate);
            intent.putExtra("timeElapsed", timeElapsed);
            intent.putExtra("nonce", nonce);
            intent.putExtra("isBlock", isBlock);
            intent.putExtra("sharesSent", sentShares);
            intent.putExtra("sharesAccepted", acceptedShares);

            sendBroadcast(intent);

            long currentTime = SystemClock.elapsedRealtime();

            if (currentTime - lastNotificationSent >= NOTIFICATION_INTERVAL){
                Notification notification = buildNotification("Mining: (" + acceptedShares + "/" + sentShares + ") - " + acceptedPercentage + "%");

                NotificationManagerCompat.from(MinerBackgroundService.this).notify(NOTIFICATION_ID, notification);

                lastNotificationSent = currentTime;
            }
        }
    }
}
