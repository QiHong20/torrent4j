package com.torrent4j.model;


import lombok.Getter;

public class PeerHandshakeMessageDecode {

    /**
     * 握手消息长度
     */
    @Getter
    private final int protocolLength;
    /**
     * 协议字符串
     */
    @Getter
    private final byte[] protocolBytes;
    /**
     * 扩展字节
     */
    @Getter
    private final byte[] extensionBytes;
    /**
     * infoHash
     */
    @Getter
    private final byte[] infoHashBytes;
    /**
     * peerId
     */
    @Getter
    private final byte[] peerIdBytes;

    public PeerHandshakeMessageDecode(int protocolLength, byte[] protocolBytes, byte[] extensionBytes, byte[] infoHashBytes, byte[] peerIdBytes) {
        this.protocolLength = protocolLength;
        this.protocolBytes = protocolBytes;
        this.extensionBytes = extensionBytes;
        this.infoHashBytes = infoHashBytes;
        this.peerIdBytes = peerIdBytes;
    }
}
