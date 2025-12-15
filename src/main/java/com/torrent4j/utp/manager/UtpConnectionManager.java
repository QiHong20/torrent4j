package com.torrent4j.utp.manager;

import com.torrent4j.utp.model.UtpConnection;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * utp 连接管理器
 */
public class UtpConnectionManager {
    /**
     * utp连接<br>
     * ip:port 唯一标识
     *
     */
    private Map<String, UtpConnection> activeConnections = new ConcurrentHashMap<>();


    public UtpConnection getNewUtpConnection(String ip, Integer port) {
        Short connectionId = getNewConnectionId();
        UtpConnection utpConnection = new UtpConnection(connectionId, ip, port);
        activeConnections.put(connectId(ip, port), utpConnection);
        return utpConnection;
    }

    public String connectId(String ip, Integer port) {
        return ip + ":" + port;
    }

    private Short getNewConnectionId() {
        byte[] data = new byte[2];
        new Random().nextBytes(data);
        return (short) (data[0] << 8 | data[1] & 0xFF);
    }


    public UtpConnection getUtpConnection(InetSocketAddress inetSocketAddress) {
        return activeConnections.get(connectId(inetSocketAddress.getAddress().getHostAddress(), inetSocketAddress.getPort()));
    }
}
