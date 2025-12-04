package com.torrent4j.dht.model;

import lombok.Getter;
import lombok.Setter;

public class PeerSession {
    /**
     * 节点
     */
    @Getter
    private final Peer peer;

    @Getter
    @Setter
    private PeerExtendedSupportInfo peerExtendedSupportInfo;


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
