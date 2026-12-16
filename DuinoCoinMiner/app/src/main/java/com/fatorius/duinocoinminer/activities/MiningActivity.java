package com.fatorius.duinocoinminer.activities;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.icu.text.SimpleDateFormat;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;
import com.fatorius.duinocoinminer.R;
import com.fatorius.duinocoinminer.infos.HardwareStats;
import com.fatorius.duinocoinminer.infos.MinerInfo;
import com.fatorius.duinocoinminer.services.MinerBackgroundService;
import com.fatorius.duinocoinminer.services.MiningConfig;
import com.fatorius.duinocoinminer.tcp.MiningNode;
import com.fatorius.duinocoinminer.tcp.NodeProvider;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.MobileAds;

import org.json.JSONException;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MiningActivity extends AppCompatActivity { //implements UIThreadMethods {
    RequestQueue requestQueue;
    final JsonObjectRequest getMiningPoolRequester;

    TextView miningNodeDisplay;
    TextView acceptedSharesTextDisplay;
    TextView hashrateDisplay;
    TextView miningLogsTextDisplay;
    TextView performancePerThread;

    Button stopMining;

    ProgressBar gettingPoolProgress;

    MiningNode node;

    String ducoUsername;
    String miningKey;
    String difficulty;
    float efficiency;
    int numberOfMiningThreads;

    int sentShares;
    int acceptedShares;

    float acceptedPercetage;

    final List<String> minerLogLines;
    final List<Integer> threadsHashrate;

    SharedPreferences sharedPreferences;

    private BroadcastReceiver broadcastReceiver;

    boolean isAppOnFocus;

    public static final String COMMUNICATION_ACTION = "com.fatorius.duinocoinminer.COMMUNICATION_ACTION";

    public MiningActivity(){
        sentShares = 0;
        acceptedShares = 0;
        acceptedPercetage = 100.0f;

        minerLogLines = new ArrayList<>();
        threadsHashrate = new ArrayList<>();

        getMiningPoolRequester = new JsonObjectRequest(
                Request.Method.GET, NodeProvider.GET_POOL_URL, null,

                response -> {
                    gettingPoolProgress.setVisibility(View.GONE);

                    try {
                        node = NodeProvider.parseNode(response);
                    } catch (JSONException e) {
                        showPoolError("Fail getting mining node: " + e.getMessage());
                        return;
                    }

                    startMining();
                },

                error -> {
                    gettingPoolProgress.setVisibility(View.GONE);

                    String errorMsg = "Fail getting mining node";

                    String errorType = error.toString();

                    switch (errorType){
                        case "com.android.volley.TimeoutError":
                            errorMsg = "Error: Timeout connecting to server.duinocoin.com";
                            break;
                        case "com.android.volley.NoConnectionError: java.net.UnknownHostException: Unable to resolve host \"server.duinocoin.com\": No address associated with hostname":
                            errorMsg = "Error: no internet connection";
                            break;
                        case "com.android.volley.ServerError":
                            errorMsg = "Error: server.duinocoin.com internal error";
                            break;
                    }

                    showPoolError(errorMsg);
                }
        );
    }

    private void startMining(){
        String newMiningText = "Mining node: " + node.name;
        miningNodeDisplay.setText(newMiningText);

        // If this session is already mining with the same settings, the service keeps it running.
        Intent miningServiceIntent = MiningConfig.startIntent(this, ducoUsername, miningKey, difficulty, numberOfMiningThreads, efficiency, node);

        startForegroundService(miningServiceIntent);

        stopMining.setOnClickListener(view -> {
            stopService(miningServiceIntent);

            Intent intent = new Intent(this, MinerBackgroundService.class);
            intent.setAction(MinerBackgroundService.ACTION_STOP_BACKGROUND_MINING);
            startService(intent);

            SharedPreferences.Editor editor = sharedPreferences.edit();
            editor.clear();
            editor.apply();

            finish();
        });
    }

    private void showPoolError(String errorMsg){
        miningNodeDisplay.setText(errorMsg);

        String stopMiningNewText = "Back";

        stopMining.setText(stopMiningNewText);

        stopMining.setOnClickListener(view -> {
            SharedPreferences.Editor editor = sharedPreferences.edit();
            editor.clear();
            editor.apply();

            finish();
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_mining);

        miningNodeDisplay = findViewById(R.id.miningNodeDisplay);
        acceptedSharesTextDisplay = findViewById(R.id.acceptedSharesDisplay);
        hashrateDisplay = findViewById(R.id.hashrateDisplayText);
        miningLogsTextDisplay = findViewById(R.id.minerlogsMultiline);
        performancePerThread = findViewById(R.id.threadPerformanceView);

        stopMining = findViewById(R.id.stopMiningButton);

        gettingPoolProgress = findViewById(R.id.gettingPoolLoading);

        sharedPreferences = getSharedPreferences(MiningConfig.PREFERENCES_NAME, MODE_PRIVATE);
        ducoUsername = sharedPreferences.getString("username_value", "---------------------");
        miningKey = sharedPreferences.getString("mining_key_value", "");
        difficulty = MinerInfo.sanitizeDifficulty(sharedPreferences.getString("difficulty_value", MinerInfo.DIFFICULTY_LOW));
        numberOfMiningThreads = HardwareStats.clampMiningThreads(sharedPreferences.getInt("threads_value", 1));

        for (int t = 0; t < numberOfMiningThreads; t++){
            threadsHashrate.add(t, 0);
        }

        int miningIntensity = sharedPreferences.getInt("mining_intensity_value", 0);

        efficiency = MinerInfo.efficiencyForIntensity(miningIntensity);

        broadcastReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent.getAction() == null || !intent.getAction().equals(COMMUNICATION_ACTION)) {
                    return;
                }

                // The node the service really mines on: it may differ from the one this screen fetched.
                String nodeName = intent.getStringExtra("nodeName");

                if (nodeName != null) {
                    String newMiningText = "Mining node: " + nodeName;
                    miningNodeDisplay.setText(newMiningText);
                }

                if (isAppOnFocus) {
                    int threadNo = intent.getIntExtra("threadNo", 0);

                    String message = intent.getStringExtra("message");

                    if (message != null) {
                        String prefix = threadNo == MinerBackgroundService.SESSION_MESSAGE ? "Miner | " : "Thread " + threadNo + " | ";
                        addNewLineFromMiner(prefix + message);
                        return;
                    }

                    int hr = intent.getIntExtra("hashrate", 0);
                    int nonceFound = intent.getIntExtra("nonce", 0);
                    float timeElapsed = intent.getFloatExtra("timeElapsed", 0.0f);

                    sentShares = intent.getIntExtra("sharesSent", 0);
                    acceptedShares = intent.getIntExtra("sharesAccepted", 0);

                    updatePercentage();

                    String minerNewLine = "Thread " + threadNo + " | Nonce found: " + nonceFound + " | Time elapsed: " + timeElapsed + "s | Hashrate: " + hr;

                    if (intent.getBooleanExtra("isBlock", false)) {
                        minerNewLine += " | Block found!";
                    }

                    addNewLineFromMiner(minerNewLine);

                    if (threadNo >= 0 && threadNo < threadsHashrate.size()) {
                        threadsHashrate.set(threadNo, hr);
                    }

                    int totalHashrate = 0;
                    StringBuilder displayHashratePerThread = new StringBuilder();

                    int threadHs;

                    for (int th = 0; th < numberOfMiningThreads; th++){
                        threadHs = threadsHashrate.get(th);
                        totalHashrate += threadHs;
                        displayHashratePerThread.append("Thread ").append(th).append(": ").append(threadHs).append("h/s \n");
                    }

                    hashrateDisplay.setText(convertHashrate(totalHashrate));
                    performancePerThread.setText(displayHashratePerThread.toString());
                }
            }
        };

        MobileAds.initialize(this, initializationStatus -> {
        });

        AdView mAdView = findViewById(R.id.mining_ad_view);

        AdRequest adRequest = new AdRequest.Builder().build();
        mAdView.loadAd(adRequest);

        // Registered before mining starts, so the service's first messages (such as its node) arrive.
        registerReceiver(broadcastReceiver, new IntentFilter(COMMUNICATION_ACTION));

        requestQueue = Volley.newRequestQueue(this);
        requestQueue.add(getMiningPoolRequester);
    }

    @Override
    public void onResume(){
        super.onResume();

        isAppOnFocus = true;
    }

    @Override
    public void onPause() {
        super.onPause();

        isAppOnFocus = false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        unregisterReceiver(broadcastReceiver);
    }

    public void addNewLineFromMiner(String line) {
        long currentTimeMillis = System.currentTimeMillis();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        Date currentDate = new Date(currentTimeMillis);
        String formattedDate = sdf.format(currentDate);

        String newLine = formattedDate + " | " + line;
        minerLogLines.add(0, newLine);

        if (minerLogLines.size() > 8){
            minerLogLines.remove(8);
        }

        StringBuilder newMultiLineText = new StringBuilder();

        for (int i = 0; i < minerLogLines.size(); i++){
            newMultiLineText.append(minerLogLines.get(i)).append("\n");
        }

        miningLogsTextDisplay.setText(newMultiLineText.toString());
    }

    private void updatePercentage(){
        acceptedPercetage = (((float) acceptedShares / (float) sentShares)) * 10000;
        acceptedPercetage = Math.round(acceptedPercetage) / 100.0f;

        String newText = "Accepted shares: " + acceptedShares + "/" + sentShares + " (" + acceptedPercetage + "%)";

        acceptedSharesTextDisplay.setText(newText);
    }

    static String convertHashrate(int hr){
        float roundedHashrate;

        if (hr >= 1_000_000){
            hr /= 1_000;
            roundedHashrate = hr / 1_000.0f;

            return roundedHashrate + "M";
        }
        else if (hr >= 1_000){
            hr /= 100;
            roundedHashrate = hr / 10.0f;
            return roundedHashrate + "k";
        }

        return String.valueOf(hr);
    }
}