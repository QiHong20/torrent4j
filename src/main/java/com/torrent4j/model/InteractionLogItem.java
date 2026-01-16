package com.torrent4j.model;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.message.receive.TorrentReceiveMessage;
import com.torrent4j.model.message.send.TorrentMessage;
import lombok.Getter;

public class InteractionLogItem {
    /**
     * 消息类型
     */
    @Getter
    private final PeerMessageTypeEnum messageType;
    /**
     * 是否是入站消息
     */
    @Getter
    private final boolean incoming;
    /**
     * 时间戳
     */
    @Getter
    private final long timestamp;

    @Getter
    private final String desc;

    /**
     * 连接模式
     */
    @Getter
    private final ConnectionMode connectionMode;

    /**
     * 是否加密
     */
    @Getter
    private final boolean isEncrypted;
    /**
     * 请求时的分片数量
     */
    @Getter
    private final int requestingPieceCount;

    public InteractionLogItem(PeerMessageTypeEnum messageType, boolean incoming, long timestamp, String desc, ConnectionMode connectionMode, boolean isEncrypted, int requestingPieceCount) {
        this.messageType = messageType;
        this.incoming = incoming;
        this.timestamp = timestamp;
        this.desc = desc;
        this.connectionMode = connectionMode;
        this.isEncrypted = isEncrypted;
        this.requestingPieceCount = requestingPieceCount;
    }

    //        /**
//         * 消息大小（字节）
//         */
//        private final int messageSize;

    public InteractionLogItem(TorrentMessage torrentMessage) {
        this.messageType = torrentMessage.getType();
        this.incoming = false;
        this.timestamp = System.currentTimeMillis();
        this.desc = torrentMessage.getChineseDesc();
        this.connectionMode = torrentMessage.getPeer().getConnectionMode();
        this.isEncrypted = torrentMessage.getPeer().getPeerMessageEncryption() != null;
        this.requestingPieceCount = torrentMessage.getPeer().getRequestingPieceCount();

//            this.messageSize = torrentMessage.toMessage().readableBytes();
    }

    public InteractionLogItem(TorrentReceiveMessage torrentReceiveMessage) {
        this.messageType = torrentReceiveMessage.getType();
        this.incoming = true;
        this.timestamp = System.currentTimeMillis();
        this.desc = torrentReceiveMessage.getChineseDesc();
        this.connectionMode = torrentReceiveMessage.getPeer().getConnectionMode();
        this.isEncrypted = torrentReceiveMessage.getPeer().getPeerMessageEncryption() != null;
        this.requestingPieceCount = torrentReceiveMessage.getPeer().getRequestingPieceCount();

//            this.messageSize = torrentMessage.toMessage().readableBytes();
    }
}
