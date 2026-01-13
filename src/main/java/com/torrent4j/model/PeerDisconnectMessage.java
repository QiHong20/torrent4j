package com.torrent4j.model;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.message.send.TorrentMessage;
import io.netty.buffer.ByteBuf;
import lombok.Getter;

public class PeerDisconnectMessage extends TorrentMessage {
    @Getter
    private final Peer peer;

    public PeerDisconnectMessage(Peer peer) {
        super(peer, PeerMessageTypeEnum.DISCONNECT);
        this.peer = peer;
    }

    @Override
    public ByteBuf toMessage() {
        return null;
    }
}
