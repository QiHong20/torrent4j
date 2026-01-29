package com.torrent4j.model;

import com.torrent4j.enums.ClientConnectEncryptionMode;
import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.enums.PeerSource;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import io.netty.buffer.ByteBuf;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

/**
 * 待连接待确认的peer（peer的初始状态
 */
@Slf4j
public class PendingPeer {


    /**
     * 连接尝试记录
     */
    private final Map<ConnectionAttempt, Integer> connectionAttempts = new ConcurrentHashMap<>();

    @Getter
    @Setter
    private byte[] fileNodeId;

    private final byte[] ipBytes;

    private final byte[] portBytes;

    @Getter
    private final ConnectionRole role;

    private byte utPexFlag;



    /**
     * 当前的连接模式
     */
    @Getter
    private ConnectionAttempt connectionAttempt;

    /**
     * 【mse】server 接收packet3 时，前面的packet1 的pad数量是随机的，该字段用于记录pad的数量大小
     */
    @Setter
    @Getter
    private int attemptPacket1Bytes = 0;


    @Getter
    @Setter
    private PeerMessageEncryption peerMessageEncryption;

    @Getter
    private final long createTimestamp = System.currentTimeMillis();
    /**
     *
     */
    @Getter
    private final PeerSource source;


    public ByteBuf getTempBuf() {
        return getPeerMessageEncryption().getTempBuf();
    }


    public void setTempBuf(ByteBuf byteBuf) {
        getPeerMessageEncryption().getTempBuf().writeBytes(byteBuf);
    }

    public void clearTempBuf() {
        getPeerMessageEncryption().getTempBuf().release();

    }

    public ScheduledFuture getScheduledFuture() {
        return getPeerMessageEncryption().getScheduledFuture();
    }

    public void setScheduledFuture(ScheduledFuture<?> schedule) {
        getPeerMessageEncryption().setScheduledFuture(schedule);
    }



    /**
     * 初始化加密处理器
     */
    public void initEncryption(TaskManager taskManager) {
        this.peerMessageEncryption = new PeerMessageEncryption(taskManager, this.fileNodeId);
    }

    public String toString() {
        return String.format("pendingPeer role is %s %s:%s,infoHash:%s", getRole(), getIp(), getPort(), fileNodeId != null ? ByteUtils.bytes2HexString(fileNodeId) : "");
    }


    public PendingPeer(ConnectionRole role, PeerSource source, byte[] fileNodeId, byte[] ipBytes, byte[] portBytes) {
        this.ipBytes = ipBytes;
        this.portBytes = portBytes;
        this.fileNodeId = fileNodeId;
        this.role = role;
        this.source = source;
    }

    public PendingPeer(ConnectionRole role, PeerSource source, String ip, int port) {
        this(role, source, null, ip, port);
    }


    public PendingPeer(ConnectionRole role, PeerSource source, byte[] fileNodeId, String ip, int port) {
        this(role, source, fileNodeId, NetUtils.parseIpToBytes(ip), NetUtils.parsePortToBytes(port));
        if (role == ConnectionRole.CLIENT) {
            if (fileNodeId == null) {
                throw new RuntimeException("fileNodeId not be null");
            }
        }
    }

    /**
     * 准备进行下一次连接
     * 进行初始化
     */
    public boolean canToNextConnect(TaskManager taskManager) {
        // 对比当前已经进行过得尝试，按照taskmanager配置 切换下一种尝试
        //UTP,TCP,加密，非加密
        this.peerMessageEncryption = null;

        ConnectionAttempt nextConnectionAttempt = selectNextConnectionAttempt(taskManager);
        if (nextConnectionAttempt == null) {
            return false;
        } else {
            this.connectionAttempt = nextConnectionAttempt;

            if (this.connectionAttempt.isEncrypted()) {
                this.initEncryption(taskManager);
            }
        }
        return true;
    }

    /**
     * 是否可以连接个 pendingPeer<br>
     * 检查是否还有可以连接的模式
     */
    private ConnectionAttempt selectNextConnectionAttempt(TaskManager taskManager) {
        // 检查是否可以再继续进行连接
        List<ConnectionMode> connectionModes = new ArrayList<>();
        List<ClientConnectEncryptionMode> serverEncryptionModes = new ArrayList<>();
        switch (taskManager.getConnectionMode()) {
            case TCP -> connectionModes.add(ConnectionMode.TCP);
            case UTP -> connectionModes.add(ConnectionMode.UTP);
            case UTP_TCP -> {
                connectionModes.add(ConnectionMode.UTP);
                connectionModes.add(ConnectionMode.TCP);
            }
        }
        switch (taskManager.getServerEncryptionMode()) {
            case NOT_ENCRYPTION -> serverEncryptionModes.add(ClientConnectEncryptionMode.NOT_ENCRYPTION);
            case ENCRYPTION_ONLY -> serverEncryptionModes.add(ClientConnectEncryptionMode.ENCRYPTION);
            default -> {
                serverEncryptionModes.add(ClientConnectEncryptionMode.ENCRYPTION);
                serverEncryptionModes.add(ClientConnectEncryptionMode.NOT_ENCRYPTION);
            }
        }


        for (ConnectionMode connectionMode : connectionModes) {
            for (ClientConnectEncryptionMode serverEncryptionMode : serverEncryptionModes) {
                //组合
                ConnectionAttempt connectionAttempt = new ConnectionAttempt(connectionMode, serverEncryptionMode == ClientConnectEncryptionMode.ENCRYPTION);
                if (!connectionAttempts.containsKey(connectionAttempt)) {
                    return connectionAttempt;
                }
            }
        }
        return null;
    }

    public String getInfoHashHex() {
        return ByteUtils.bytes2HexString(fileNodeId);
    }

    public static String getMapKey(String ip, int port) {
        return NetUtils.convertIpPort(ip, port);
    }

    public String getIp() {
        return NetUtils.convertIp(ipBytes);
    }

    public Integer getPort() {
        return NetUtils.convertPort(portBytes);
    }

    public static PendingPeer parseFromDht(byte[] nodeData, byte[] infoHashBytes) {
        //ipv4
        if (nodeData.length <= 6) {
            return new PendingPeer(ConnectionRole.CLIENT, PeerSource.DHT, infoHashBytes, Arrays.copyOfRange(nodeData, 0, 4), Arrays.copyOfRange(nodeData, 4, 6));
        } else {
            return new PendingPeer(ConnectionRole.CLIENT, PeerSource.DHT, infoHashBytes, Arrays.copyOfRange(nodeData, 0, 16), Arrays.copyOfRange(nodeData, 16, 18));

        }
    }

    public void finishThisAttempt() {
        if (this.connectionAttempt != null) {
            this.connectionAttempts.put(this.connectionAttempt, 1);
            this.connectionAttempt = null;
        }
        this.peerMessageEncryption = null;
    }

    public String getIpPort() {
        return NetUtils.convertIpPort(getIp(), getPort());
    }


}
