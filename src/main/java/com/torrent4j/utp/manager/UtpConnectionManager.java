package com.torrent4j.utp.manager;

import com.torrent4j.dht.model.PendingPeer;
import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.utils.NetUtils;
import com.torrent4j.utp.model.UtpConnection;
import lombok.extern.slf4j.Slf4j;

import java.security.MessageDigest;
import java.util.Map;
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
                log.debug("当前utp连接：{}", activeConnections.values().stream().filter(UtpConnection::isConnected).count());
                try {
                    Thread.sleep(10000);
                } catch (InterruptedException e) {

                }
            }
        });
    }

    /**
     * 生成connectionId
     *
     * @param ip
     * @param port
     * @return
     */
    private UtpConnection getNewUtpConnection(String ip, Integer port) {
        Short connectionId = getFixConnectionId(ip, port);
        UtpConnection utpConnection = new UtpConnection(connectionId, ip, port, taskManager);
        activeConnections.put(connectId(ip, port), utpConnection);
        return utpConnection;
    }

    /**
     * 通过外部传入connectionId
     */
    private UtpConnection getNewUtpConnection(Short connectionId, String ip, Integer port) {
        UtpConnection utpConnection = new UtpConnection(connectionId, ip, port, taskManager);
        activeConnections.put(connectId(ip, port), utpConnection);
        return utpConnection;
    }

    public String connectId(String ip, Integer port) {
        return ip + ":" + port;
    }

    /**
     * 针对ip和port固定连接id
     */
    private Short getFixConnectionId(String remoteIp, int remotePort) {

        byte[] data = new byte[2];
        long seed = ipPortToSeed(remoteIp, remotePort);


        Random random = new Random(seed);
        random.nextBytes(data);
        return (short) (data[0] << 8 | data[1] & 0xFF);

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
    public UtpConnection getClientUtpConnectionOrGenerate(String ip, int port, PendingPeer pendingPeer) {
        UtpConnection utpConnection = activeConnections.get(connectId(ip, port));
        if (utpConnection == null) {
            //判断是否支持utp
            if (taskManager.getConnectionMode() == ConnectionMode.TCP) {
                throw new RuntimeException("不支持utp");
            }
            utpConnection = getNewUtpConnection(ip, port);
        }
        utpConnection.setPendingPeer(pendingPeer);
        return utpConnection;
    }

    /**
     * 接收端调用
     */
    public UtpConnection getServerUtpConnectionOrGenerate(Short connectionId, String ip, int port) {
        UtpConnection utpConnection = activeConnections.get(connectId(ip, port));
        if (utpConnection == null) {
            //判断是否支持utp
            if (taskManager.getConnectionMode() == ConnectionMode.TCP) {
                throw new RuntimeException("不支持utp");
            }

            return getNewUtpConnection(connectionId, ip, port);
        }
        return utpConnection;
    }
}
