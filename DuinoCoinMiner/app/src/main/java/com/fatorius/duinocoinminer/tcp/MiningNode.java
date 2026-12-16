package com.fatorius.duinocoinminer.tcp;

/** A Duino-Coin node to mine on, as returned by the node list (getPool). */
public class MiningNode {
    public final String name;
    public final String ip;
    public final int port;

    public MiningNode(String name, String ip, int port) {
        this.name = name;
        this.ip = ip;
        this.port = port;
    }

    @Override
    public String toString() {
        return name + " (" + ip + ":" + port + ")";
    }
}
