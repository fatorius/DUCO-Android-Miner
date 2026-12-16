package com.fatorius.duinocoinminer.tcp;

import com.fatorius.duinocoinminer.BuildConfig;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * The node all mining threads of a session share. Fetches one from the node list when there is none,
 * and fetches a new one when a thread keeps failing on the current node, once for all threads.
 */
public class NodeProvider {
    /** https://server.duinocoin.com/getPool, or a local test list in debug builds made with -PnodeList. */
    public static final String GET_POOL_URL = BuildConfig.NODE_LIST_URL;

    private static final int HTTP_TIMEOUT_MS = 10_000;

    /** Waits between node list retries grow by this much, like the official PC miner (2s, 4s, 6s...). */
    private static final long FETCH_RETRY_STEP_MS = 2_000;
    private static final long FETCH_RETRY_MAX_MS = 120_000;

    /**
     * After a failed attempt to replace the node, other threads stay on it for this long instead of
     * asking the node list again (about one round of 3 reconnect attempts).
     */
    private static final long REPLACE_COOLDOWN_NS = 30_000_000_000L;

    public interface Listener {
        void onNodeChanged(MiningNode node);
        void onNodeListError(String message);
    }

    private final Listener listener;

    private MiningNode current;

    /** When an attempt to replace {@link #current} last failed, or 0 if it hasn't. */
    private long lastReplaceFailureNs = 0;

    /** @param initialNode node to start on, or null to fetch one from the node list */
    public NodeProvider(MiningNode initialNode, Listener listener) {
        this.current = initialNode;
        this.listener = listener;
    }

    /** The node to mine on. Blocks, retrying the node list, until there is one. */
    public synchronized MiningNode current() throws InterruptedException {
        long retryDelay = FETCH_RETRY_STEP_MS;

        while (current == null) {
            try {
                setCurrent(fetchNode());
            }
            catch (IOException e) {
                listener.onNodeListError("Could not get a mining node: " + e.getMessage() + ". Retrying in " + (retryDelay / 1000) + "s");
                Thread.sleep(retryDelay);
                retryDelay = Math.min(retryDelay + FETCH_RETRY_STEP_MS, FETCH_RETRY_MAX_MS);
            }
        }

        return current;
    }

    /**
     * Called by a thread that kept failing on {@code failedNode}. Fetches a new node, unless another
     * thread already replaced it. If the node list can't be reached, keeps the current node.
     */
    public synchronized MiningNode replace(MiningNode failedNode) throws InterruptedException {
        if (current != failedNode) {
            return current();
        }

        // Another thread just tried and the node list failed: don't ask it again for each thread.
        if (lastReplaceFailureNs != 0 && System.nanoTime() - lastReplaceFailureNs < REPLACE_COOLDOWN_NS) {
            return current;
        }

        try {
            setCurrent(fetchNode());
        }
        catch (IOException e) {
            lastReplaceFailureNs = System.nanoTime();
            listener.onNodeListError("Could not get a new mining node: " + e.getMessage() + ". Staying on " + current.name);
        }

        return current;
    }

    private void setCurrent(MiningNode node) {
        current = node;
        lastReplaceFailureNs = 0;
        listener.onNodeChanged(node);
    }

    /** Asks the node list for the node to mine on. */
    public static MiningNode fetchNode() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(GET_POOL_URL).openConnection();
        connection.setConnectTimeout(HTTP_TIMEOUT_MS);
        connection.setReadTimeout(HTTP_TIMEOUT_MS);

        try {
            int status = connection.getResponseCode();

            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("node list returned HTTP " + status);
            }

            StringBuilder body = new StringBuilder();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    body.append(line);
                }
            }

            JSONObject response = new JSONObject(body.toString());

            if (!response.optBoolean("success", true)) {
                throw new IOException(response.optString("message", "node list unavailable"));
            }

            return parseNode(response);
        }
        catch (JSONException e) {
            throw new IOException("invalid node list response: " + e.getMessage(), e);
        }
        finally {
            connection.disconnect();
        }
    }

    /** Reads a getPool response: {"success":true,"name":...,"ip":...,"port":...}. */
    public static MiningNode parseNode(JSONObject response) throws JSONException {
        if (!response.optBoolean("success", true)) {
            throw new JSONException(response.optString("message", "node list unavailable"));
        }

        return new MiningNode(response.getString("name"), response.getString("ip"), response.getInt("port"));
    }
}
