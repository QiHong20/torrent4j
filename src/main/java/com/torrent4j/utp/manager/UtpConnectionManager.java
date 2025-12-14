package com.torrent4j.utp.manager;

import com.torrent4j.utp.model.UtpConnection;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * utp 连接管理器
 */
public class UtpConnectionManager {
    /**
     * utp连接
     */
    private Map<Short, UtpConnection> activeConnections = new ConcurrentHashMap<>();


    public UtpConnection getNewUtpConnection(String ip, Integer port) {
        Short connectionId = getNewConnectionId();
        return new UtpConnection(connectionId, ip, port);
    }

    private Short getNewConnectionId() {
        byte[] data = new byte[2];
        new Random().nextBytes(data);
        short connectionId = (short) (data[0] << 8 | data[1] & 0xFF);
        if (activeConnections.containsKey(connectionId)) {
            return getNewConnectionId();
        }
        return connectionId;
    }


    public UtpConnection getUtpConnection(short connectionId) {
        return activeConnections.get(connectionId);
    }
}
