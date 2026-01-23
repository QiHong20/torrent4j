package com.torrent4j.dht.model;

import com.torrent4j.kad.KadNode;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.util.Arrays;

/**
 * dht 网络node
 */
@Slf4j
public class DhtNode extends KadNode {
    private final byte[] ipBytes;
    private final byte[] portBytes;

    // 新增：记录“上次向该节点发送请求的时间戳”（频率控制核心字段）
    @Getter
    private long lastRequestTime = 0;

    public DhtNode(byte[] nodeId, String ip, Integer port) {
        super(nodeId);

        if (ip == null || ip.isBlank()) {
            throw new IllegalArgumentException("IP地址不能为空");
        }
        if (port == null || port < 0 || port > 65535) {
            throw new IllegalArgumentException("端口必须在0-65535之间");
        }

        // 2. 字符串IP转换为byte[]（适配IPv4/IPv6）
        this.ipBytes = NetUtils.parseIpToBytes(ip);

        // 3. 整数端口转换为2字节byte[]（大端序，网络字节序标准）
        this.portBytes = NetUtils.parsePortToBytes(port);

    }

    public DhtNode(byte[] nodeId, byte[] ip, byte[] port) {
        super(nodeId);
        this.ipBytes = ip;
        this.portBytes = port;
    }

    public byte[] toNodeData() {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bos.write(nodeId.getId());
            bos.write(ipBytes);
            bos.write(portBytes);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("toNodeData error is ", e);
            throw new RuntimeException(e);
        }
    }

    public boolean isIpv4() {
        return ipBytes.length == 4;
    }

    public boolean isIpv6() {
        return ipBytes.length == 16;
    }

    public String getIp() {
        return NetUtils.convertIp(ipBytes);

    }


    public Integer getPort() {
        return NetUtils.convertPort(portBytes);
    }

    public static DhtNode parse(byte[] nodeIdData, InetSocketAddress sender) {
        return new DhtNode(
                Arrays.copyOfRange(nodeIdData, 0, 20),
                sender.getAddress().getHostAddress(),
                sender.getPort()
        );
    }

    public static DhtNode parse(byte[] nodeData) {
        if (nodeData.length == 26) {
            return new DhtNode(
                    Arrays.copyOfRange(nodeData, 0, 20),
                    Arrays.copyOfRange(nodeData, 20, 24),
                    Arrays.copyOfRange(nodeData, 24, 26)
            );
        } else {
            return new DhtNode(
                    Arrays.copyOfRange(nodeData, 0, 20),
                    Arrays.copyOfRange(nodeData, 20, 36),
                    Arrays.copyOfRange(nodeData, 36, 38)
            );
        }
    }


    public InetSocketAddress getAddress() {
        return new InetSocketAddress(getIp(), getPort());
    }

    public String toString() {
        return "DhtNode{" +
                " ip='" + getIp() +
                ", port=" + getPort() +
                ", nodeId='0x" + ByteUtils.bytes2HexString(nodeId.getId())
                + "}";
    }

    /**
     *
     */
    public boolean canRequest() {
        return (System.currentTimeMillis() - getLastRequestTime()) > 15 * 1000;
    }

    public void updateRequestTime() {
        this.lastRequestTime = System.currentTimeMillis();
    }
}
