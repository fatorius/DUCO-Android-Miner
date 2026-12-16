package com.fatorius.duinocoinminer.tcp;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * One connection to a Duino-Coin node. Messages are comma-separated lines of UTF-8 text.
 */
public class Client implements Closeable {
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 15_000;

    private final Socket socket;
    private final PrintWriter socketSender;
    private final BufferedReader socketReader;

    private final String serverVersion;

    public Client(String ip, int port) throws IOException {
        socket = new Socket();

        try {
            socket.connect(new InetSocketAddress(ip, port), CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(READ_TIMEOUT_MS);

            socketSender = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), false);
            socketReader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

            // The node sends its version (e.g. "3.0") as soon as the connection opens.
            serverVersion = readLine();
        }
        catch (IOException e) {
            socket.close();
            throw e;
        }
    }

    public String getServerVersion(){
        return serverVersion;
    }

    public void send(String msg) throws IOException {
        socketSender.print(msg);
        socketSender.print('\n');
        socketSender.flush();

        if (socketSender.checkError()){
            throw new IOException("Failed to send data to the node");
        }
    }

    public String readLine() throws IOException {
        String receivedMsg = socketReader.readLine();

        if (receivedMsg == null){
            throw new EOFException("Connection closed by the node");
        }

        return receivedMsg.trim();
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
