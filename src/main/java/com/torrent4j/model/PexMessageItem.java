package com.torrent4j.model;

import com.torrent4j.utils.NetUtils;
import lombok.Getter;

/**
 * pex消息item
 * https://www.bittorrent.org/beps/bep_0011.html
 */
public class PexMessageItem {

    @Getter
    private final byte[] ipBytes;
    @Getter
    private final byte[] portBytes;
    /***
     * 0x01: 倾向于加密，如扩展握手的e字段所示
     * 0x02: 种子/仅上传
     * 0x04: 支持uTP
     * 0x08: 对等方在扩展握手时表明支持ut_holepunch
     * 0x10: 出站连接，对等方可达
     */
    @Getter
    private final byte flag;
    /**
     * 是否dropped
     */
    @Getter
    private final boolean isDropped;

    public PexMessageItem(byte[] ipBytes, byte[] port, boolean isDropped, byte flag) {
        this.ipBytes = ipBytes;
        this.portBytes = port;
        this.flag = flag;
        this.isDropped = isDropped;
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

    /**
     * 支持uTP
     */
    public boolean supportUtp() {
        return (flag & 0x04) != 0;
    }

    /**
     * 对等方在扩展握手时表明支持ut_holepunch
     *
     * @
     */
    public boolean supportHolePunch() {
        return (flag & 0x08) != 0;
    }

    /**
     * 0x10	outgoing connection, peer is reachable
     * 该peer是可到达的
     */
    public boolean isConnectable() {
        return (flag & 0x10) != 0;
    }

    /**
     * 该peer是做种模式
     *
     */
    public boolean isSeed() {
        return (flag & 0x02) != 0;
    }

    /**
     * 该peer握手时倾向于加密
     */
    public boolean isEncrypted() {
        return (flag & 0x01) != 0;
    }
}
