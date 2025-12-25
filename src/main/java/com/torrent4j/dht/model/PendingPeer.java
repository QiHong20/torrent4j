package com.torrent4j.dht.model;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;

/**
 * 待连接待确认的peer（peer的初始状态
 */
@Slf4j
public class PendingPeer {


    @Getter
    @Setter
    private byte[] fileNodeId;

    private final byte[] ipBytes;

    private final byte[] portBytes;

    @Getter
    private final ConnectionRole role;


    /**
     * 连接的模式<br>
     * 混合模式时 UTP=>UTP&TCP=>终止
     * 单一模式时 set后=>终止
     */
    @Getter
    @Setter
    private ConnectionMode connectionMode;


    @Getter
    @Setter
    private PeerMessageEncryption peerMessageEncryption;

    @Getter
    private final long createTimestamp = System.currentTimeMillis();


    /**
     * 初始化加密处理器
     */
    public void initEncryption() {
        this.peerMessageEncryption = PeerMessageEncryption.initClient(this.fileNodeId);
    }

    public String toString() {
        return String.format("pendingPeer role is %s %s:%s,infoHash:%s", getRole(), getIp(), getPort(), fileNodeId != null ? ByteUtils.bytes2HexString(fileNodeId) : "");
    }


    public PendingPeer(ConnectionRole role, byte[] fileNodeId, byte[] ipBytes, byte[] portBytes) {
        this.ipBytes = ipBytes;
        this.portBytes = portBytes;
        this.fileNodeId = fileNodeId;
        this.role = role;
    }

    public PendingPeer(ConnectionRole role, String ip, int port) {
        this(role, null, ip, port);
    }


    public PendingPeer(ConnectionRole role, byte[] fileNodeId, String ip, int port) {
        this(role, fileNodeId, NetUtils.parseIpToBytes(ip), NetUtils.parsePortToBytes(port));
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

    public static PendingPeer parse(byte[] nodeData, byte[] infoHashBytes) {
        //ipv4
        if (nodeData.length <= 6) {
            return new PendingPeer(ConnectionRole.CLIENT, infoHashBytes, Arrays.copyOfRange(nodeData, 0, 4), Arrays.copyOfRange(nodeData, 4, 6));
        } else {
            return new PendingPeer(ConnectionRole.CLIENT, infoHashBytes, Arrays.copyOfRange(nodeData, 0, 16), Arrays.copyOfRange(nodeData, 16, 18));

        }
    }
}
