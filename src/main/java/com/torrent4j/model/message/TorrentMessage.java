package com.torrent4j.model.message;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import io.netty.buffer.ByteBuf;
import lombok.Getter;

public abstract class TorrentMessage {

    /**
     * 消息类型
     */

    @Getter
    protected final PeerMessageTypeEnum type;
    @Getter
    protected final Peer peer;

    public TorrentMessage(Peer peer, PeerMessageTypeEnum type) {
        this.peer = peer;
        this.type = type;
    }

    public abstract ByteBuf toMessage();
}
