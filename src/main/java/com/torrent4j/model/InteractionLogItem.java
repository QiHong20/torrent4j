package com.torrent4j.model;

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

    //TODO 连接模式
    //TODO 是否加密
//        /**
//         * 消息大小（字节）
//         */
//        private final int messageSize;

    public InteractionLogItem(TorrentMessage torrentMessage) {
        this.messageType = torrentMessage.getType();
        this.incoming = false;
        this.timestamp = System.currentTimeMillis();
        this.desc = torrentMessage.getChineseDesc();
//            this.messageSize = torrentMessage.toMessage().readableBytes();
    }

    public InteractionLogItem(TorrentReceiveMessage torrentReceiveMessage) {
        this.messageType = torrentReceiveMessage.getType();
        this.incoming = true;
        this.timestamp = System.currentTimeMillis();
        this.desc = torrentReceiveMessage.getChineseDesc();
//            this.messageSize = torrentMessage.toMessage().readableBytes();
    }
}
