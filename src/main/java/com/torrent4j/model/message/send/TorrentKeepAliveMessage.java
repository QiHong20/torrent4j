package com.torrent4j.model.message.send;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TorrentKeepAliveMessage extends TorrentMessage {


    public TorrentKeepAliveMessage(Peer peer) {
        super(peer, PeerMessageTypeEnum.KEEP_ALIVE);
    }

    @Override
    public ByteBuf toMessage() {
        return this.encrypt(Unpooled.buffer(4).writeInt(0));
    }
}
