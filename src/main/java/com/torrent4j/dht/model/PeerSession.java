package com.torrent4j.dht.model;

import lombok.Data;
import lombok.Getter;
import lombok.Setter;

/**
 * 节点会话维护
 */
public class PeerSession {
    /**
     * 节点
     */
    @Getter
    private final Peer peer;
    /**
     * 对方节点扩展支持信息
     */
    @Getter
    @Setter
    private PeerExtendedSupportInfo peerExtendedSupportInfo;
    /**
     * 对面的状态
     */
    @Getter
    private final PeerSessionInfo peerSessionInfo = new PeerSessionInfo();
    /**
     * 本机的状态
     */
    @Getter
    private final PeerSessionInfo mySessionInfo = new PeerSessionInfo();

    /**
     * 检测是否需要获取metadata数据
     */
    public void checkGetMetadata() {
        if (!peerSessionInfo.isChoked && peerSessionInfo.isInterested) {

        }
    }


    @Data
    public static class PeerSessionInfo {
        /**
         * 是否被阻塞
         */
        private Boolean isChoked = true;
        /**
         * 是否感兴趣
         */
        private Boolean isInterested;
    }


    public static class PeerExtendedSupportInfo {

        /**
         * 原始8个备用字节（BT握手包的reserved字段，核心存储）
         * 初始值全0（无任何扩展能力）
         */
        @Getter
        private final byte[] reservedBytes;
        @Getter
        private final Boolean supportFastExtension;
        @Getter
        private final Boolean supportDHT;
        @Getter
        private final Boolean supportMetadataExtension;

        public PeerExtendedSupportInfo(byte[] reservedBytes) {
            this.reservedBytes = reservedBytes;
            this.supportFastExtension = (reservedBytes[7] & 0x04) != 0;
            this.supportDHT = (reservedBytes[7] & 0x01) != 0;
            this.supportMetadataExtension = (reservedBytes[5] & 0x10) != 0;
        }
    }


    public PeerSession(Peer peer) {
        this.peer = peer;
    }
}
