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
import com.fatorius.duinocoinminer.infos.HardwareStats;
import com.fatorius.duinocoinminer.infos.MinerInfo;
import com.fatorius.duinocoinminer.threads.MiningThread;
import com.fatorius.duinocoinminer.threads.ServiceCommunicationMethods;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class MinerBackgroundService extends Service implements ServiceCommunicationMethods {
    public static final String ACTION_STOP_BACKGROUND_MINING = "com.fatorius.duinocoinminer.STOP_BACKGROUND_MINING";

    private static final int NOTIFICATION_INTERVAL = 30_000;

    private PowerManager.WakeLock wakeLock;

    List<Thread> miningThreads;
    List<Integer> threadsHashrate;

    int numberOfMiningThreads;

    int sentShares = 0;
    int acceptedShares = 0;

    float acceptedPercetage = 0.0f;

    long lastNotificationSent = 0;

    NotificationChannel channel;
    PendingIntent pendingIntent;

    private static final int NOTIFICATION_ID = 1;

    @Override
    public void onCreate(){
        super.onCreate();

        channel = new NotificationChannel(
                "duinoCoinAndroidMinerChannel",
                "MinerServicesNotification",
                NotificationManager.IMPORTANCE_MIN
        );

        getSystemService(NotificationManager.class).createNotificationChannel(channel);

        miningThreads = new ArrayList<>();
        threadsHashrate = new ArrayList<>();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        assert intent != null;
        String action = intent.getAction();

        if (MinerBackgroundService.ACTION_STOP_BACKGROUND_MINING.equals(action)) {
            stopForegroundService();

            stopForeground(true);
            stopSelf();

            return START_STICKY;
        }

        PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DuinoCoinMiner::MinerServiceWaveLock");
        wakeLock.acquire();

        String poolIp = intent.getStringExtra("poolIp");

        String ducoUsername = intent.getStringExtra("ducoUsername");
        String ducoMiningKey = intent.getStringExtra("ducoMiningKey");
        String difficulty = MinerInfo.sanitizeDifficulty(intent.getStringExtra("difficulty"));

        numberOfMiningThreads = HardwareStats.clampMiningThreads(intent.getIntExtra("numberOfThreads", 1));

        // One random ID shared by every thread of this session, so the wallet groups them as one miner.
        int minerId = new Random().nextInt(MinerInfo.MAX_MINER_ID + 1);

        int poolPort = intent.getIntExtra("poolPort", 0);

        float efficiency = intent.getFloatExtra("efficiency", 0);

        Intent notificationIntent = new Intent(this, ServiceNotificationActivity.class);
        pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(this, "duinoCoinAndroidMinerChannel")
                .setContentTitle("Duino Coin Android Miner")
                .setContentText("The Miner is running in the background")
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentIntent(pendingIntent)
                .addAction(R.drawable.ic_launcher_foreground, "Stop mining", pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setTicker("The Miner is running")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();

        int type = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R){
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
        }

        startForeground(NOTIFICATION_ID, notification, type);

        miningThreads = new ArrayList<>();
        threadsHashrate = new ArrayList<>();

        for (int t = 0; t < numberOfMiningThreads; t++){
            Thread miningThread = new Thread(
                    new MiningThread(poolIp, poolPort, ducoUsername, ducoMiningKey, difficulty, minerId, efficiency, t, this),
                    MiningThread.MINING_THREAD_NAME_ID
            );

            miningThreads.add(miningThread);
        }

        for (int t = 0; t < numberOfMiningThreads; t++){
            miningThreads.get(t).start();
            threadsHashrate.add(0);
        }

        if (wakeLock.isHeld()) {
            wakeLock.release();
        }

        return START_STICKY;
    }

    private void stopForegroundService() {
        Map<Thread, StackTraceElement[]> allThreads = Thread.getAllStackTraces();

        for (Map.Entry<Thread, StackTraceElement[]> entry : allThreads.entrySet()) {
            Thread thread = entry.getKey();

            if (thread.getName().equals(MiningThread.MINING_THREAD_NAME_ID)){
                thread.interrupt();
            }
        }

        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        stopForegroundService();
    }

    @Override
    public IBinder onBind(Intent intent) {
        // TODO: Return the communication channel to the service.
        throw new UnsupportedOperationException("Not yet implemented");
    }

    @Override
    public synchronized void newShareSent() {
        sentShares++;
    }

    @Override
    public synchronized void newShareRejected(int threadNo, String reason) {
        minerMessage(threadNo, "Share rejected: " + reason);
    }

    @Override
    public void minerMessage(int threadNo, String message) {
        Intent intent = new Intent(MiningActivity.COMMUNICATION_ACTION);

        intent.putExtra("threadNo", threadNo);
        intent.putExtra("message", message);

        sendBroadcast(intent);
    }

    @Override
    public synchronized void newShareAccepted(int threadNo, int hashrate, float timeElapsed, int nonce, boolean isBlock) {
        acceptedShares++;

        acceptedPercetage = (((float) acceptedShares / (float) sentShares)) * 10000;
        acceptedPercetage = Math.round(acceptedPercetage) / 100.0f;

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
            Notification notification = new NotificationCompat.Builder(this, "duinoCoinAndroidMinerChannel")
                    .setContentTitle("Duino Coin Android Miner")
                    .setContentText("Mining: (" + acceptedShares + "/" + sentShares + ") - " + acceptedPercetage + "%")
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentIntent(pendingIntent)
                    .addAction(R.drawable.ic_launcher_foreground, "Stop mining", pendingIntent)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setTicker("The Miner is running")
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .build();

            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification);

            lastNotificationSent = currentTime;
        }
    }
}