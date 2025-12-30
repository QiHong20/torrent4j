package com.torrent4j.utp.manager;

import com.torrent4j.dht.model.PendingPeer;
import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.server.message.UtpMessage;
import com.torrent4j.utils.NetUtils;
import com.torrent4j.utp.model.UtpConnection;
import com.torrent4j.utp.model.UtpPacket;
import lombok.extern.slf4j.Slf4j;

import java.security.MessageDigest;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * utp 连接管理器
 */
@Slf4j
public class UtpConnectionManager {
    /**
     * utp连接<br>
     * ip:port 唯一标识
     *
     */
    private Map<String, UtpConnection> activeConnections = new ConcurrentHashMap<>();

    private final TaskManager taskManager;
    private final ExecutorService cleanTask = Executors.newSingleThreadExecutor();


    public UtpConnectionManager(TaskManager taskManager) {
        this.taskManager = taskManager;
        cleanTask.submit(() -> {
            while (true) {
                activeConnections.entrySet().removeIf(entry -> entry.getValue().isFinished());
//                log.debug("当前utp连接：{}", activeConnections.values().stream().filter(UtpConnection::isConnected).count());
                try {
                    Thread.sleep(10000);
                } catch (InterruptedException e) {

                }
            }
        });
    }


    /**
     * 通过外部传入connectionId
     */
    private UtpConnection getNewUtpConnection(ConnectionRole role, Short connectionId, String ip, Integer port) {
        UtpConnection utpConnection = new UtpConnection(role, connectionId, ip, port, taskManager, this);
        activeConnections.put(connectId(ip, port), utpConnection);
        return utpConnection;
    }

    /**
     * 通过外部传入connectionId
     */
    private UtpConnection getNewUtpConnection(ConnectionRole role, Short connectionId, PendingPeer pendingPeer) {
        UtpConnection utpConnection = new UtpConnection(role, connectionId, pendingPeer, taskManager, this);
        activeConnections.put(connectId(pendingPeer.getIp(), pendingPeer.getPort()), utpConnection);
        return utpConnection;
    }

    public String connectId(String ip, Integer port) {
        return NetUtils.convertIpPort(ip, port);
    }

    public void removeUtpConnection(String ip, int port) {
        this.activeConnections.remove(connectId(ip, port));
    }

    /**
     * 辅助方法：将 IP+端口 转为 long 种子（确保同一 IP+端口 生成相同种子）
     */
    private long ipPortToSeed(String remoteIp, int remotePort) {
        try {
            byte[] ipBytes = NetUtils.parseIpToBytes(remoteIp);
            // 2. 用 SHA-1 哈希 IP 字节数组（生成 20 字节哈希值，确保 IPv6 信息不丢失）
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            byte[] ipHash = sha1.digest(ipBytes);
            // 3. 截取哈希值前 8 字节（64 位），转为 long 类型（避免溢出）
            long ipHashLong = 0;
            for (int i = 0; i < 8; i++) { // 只取前 8 字节，刚好适配 long（64位）
                ipHashLong = (ipHashLong << 8) | (ipHash[i] & 0xFF);
            }
            // 4. 种子 = IP哈希值（64位） * 端口范围（65536） + 端口（确保 IP+端口 唯一）
            // 用异或（^）替代乘法，进一步避免溢出（long 足够容纳，异或更安全）
            return (ipHashLong << 16) ^ (remotePort & 0xFFFF);

        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * 一般是发送端调用
     */
    public UtpConnection generateClientUtpConnection(String ip, int port, PendingPeer pendingPeer) {
        if (taskManager.getConnectionMode() == ConnectionMode.TCP) {
            throw new RuntimeException("不支持utp");
        }
        //清除旧的utp连接
        String utpConnectionKey = connectId(ip, port);
        activeConnections.remove(utpConnectionKey);
        UtpConnection newUtpConnection = getNewUtpConnection(ConnectionRole.CLIENT, (short) new Random().nextInt(65535), pendingPeer);
        activeConnections.put(utpConnectionKey, newUtpConnection);
        return newUtpConnection;
    }

    /**
     * 创建被连接的utp连接
     */
    public UtpConnection generateServerUtpConnection(Short connectionId, String ip, int port) {
        //判断是否支持utp
        if (taskManager.getConnectionMode() == ConnectionMode.TCP) {
            throw new RuntimeException("不支持utp");
        }
        //清除旧的utp连接
        activeConnections.remove(connectId(ip, port));

        UtpConnection newUtpConnection = getNewUtpConnection(ConnectionRole.SERVER, connectionId, ip, port);
        activeConnections.put(connectId(ip, port), newUtpConnection);
        return newUtpConnection;
    }

    /**
     * 接收端调用
     */
    public UtpConnection getUtpConnection(String ip, int port) {
        return activeConnections.get(connectId(ip, port));

    }

    /**
     * utp 连接管理器接受消息后分发给utpConnection,此处拦截syn，创建utpConnection
     *
     * @param msg
     */
    public void onMessage(UtpMessage msg) {

        UtpPacket packet = msg.getPacket();
        String ip = msg.getSender().getAddress().getHostAddress();
        int port = msg.getSender().getPort();
        //初始化
        switch (packet.getType()) {
            case ST_SYN -> {
                //收到新的st_syn连接请求，删除本地旧的utpConnection
                UtpConnection utpConnection = taskManager
                        .getUdpServer()
                        .getUtpConnectionManager()
                        .generateServerUtpConnection(packet.getConnectionId(), ip, port);
                utpConnection.onMessage(msg);
            }
            default -> {
                UtpConnection utpConnection = taskManager
                        .getUdpServer()
                        .getUtpConnectionManager()
                        .getUtpConnection(ip, port);

                //残留在网络中的数据，忽略
                if (utpConnection == null) {
                    if (packet.getType() != UtpPacket.PacketType.ST_FIN) {
                        log.warn("未知的utp数据：{}", packet);
                    }
//                    if (taskManager.printUtpLog()) {
//                        log.warn("残留utp数据1，忽略，ip:{},port:{},收到的type:{},connectionId:{}", ip, port, packet.getType(), packet.getConnectionId());
//                    }
                    return;
                }

                if (!validMessage(utpConnection, packet)) {
//                    if (taskManager.printUtpLog()) {
//                        log.warn("残留utp数据2，忽略，ip:{},port:{},当前的state:{},当前connectionId:{},收到的connectionId:{}", ip, port, utpConnection.getState(), utpConnection.getConnectionId(), packet.getConnectionId());
//                    }
                    return;
                }
                utpConnection.onMessage(msg);
            }


        }
    }

    private boolean validMessage(UtpConnection utpConnection, UtpPacket packet) {
        if (utpConnection.getRole() == ConnectionRole.CLIENT) {
            switch (utpConnection.getState()) {

                case CS_CONNECTED, CS_SYN_SENT -> {
                    return Objects.equals((short) (utpConnection.getConnectionId() - 1), packet.getConnectionId());
                }
                case CONNECTING -> {
                    return Objects.equals(utpConnection.getConnectionId(), packet.getConnectionId());
                }

            }

        } else {
            //SERVER

            switch (utpConnection.getState()) {

                case CS_CONNECTED, CS_SYN_RECV -> {
                    return Objects.equals(utpConnection.getConnectionId(), (short) (packet.getConnectionId() - 1));
                }
                case CONNECTING -> {
                    return Objects.equals(utpConnection.getConnectionId(), packet.getConnectionId());
                }

            }
        }
        throw new RuntimeException("未知的情况");


    }


}
