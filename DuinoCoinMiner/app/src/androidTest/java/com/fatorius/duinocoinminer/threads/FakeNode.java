package com.fatorius.duinocoinminer.threads;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Random;

/** A scripted Duino-Coin node on localhost, for driving a MiningThread in tests. */
class FakeNode implements Closeable {
    private static final int TIMEOUT_MS = 20_000;

    private final ServerSocket server;
    private final Random random = new Random();

    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;

    FakeNode() throws IOException {
        server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
        server.setSoTimeout(TIMEOUT_MS);
    }

    int port() {
        return server.getLocalPort();
    }

    /** Waits for the miner to connect and greets it with a version line, like a real node. */
    void acceptMiner() throws IOException {
        socket = server.accept();
        socket.setSoTimeout(TIMEOUT_MS);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        send("3.0");
    }

    String readLine() throws IOException {
        String line = in.readLine();
        if (line == null) {
            throw new EOFException("miner closed the connection");
        }
        return line;
    }

    void send(String line) {
        out.print(line + "\n");
        out.flush();
    }

    /** Sends a job whose answer is {@code nonce}. */
    void sendJob(int nonce, int difficulty) throws Exception {
        String lastHash = String.format(Locale.US, "%040x", new java.math.BigInteger(160, random));
        send(lastHash + "," + sha1Hex(lastHash + nonce) + "," + difficulty);
    }

    void dropMiner() throws IOException {
        socket.close();
    }

    @Override
    public void close() throws IOException {
        if (socket != null) {
            socket.close();
        }
        server.close();
    }

    static String sha1Hex(String text) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-1").digest(text.getBytes(StandardCharsets.US_ASCII));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }
}
