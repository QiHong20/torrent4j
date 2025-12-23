package com.torrent4j.model.message.send;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TorrentNotInterestedMessage extends TorrentMessage {


    public TorrentNotInterestedMessage(Peer peer) {
        super(peer, PeerMessageTypeEnum.NOT_INTERESTED);
    }

    @Override
    public ByteBuf toMessage() {
        ByteBuf buf = Unpooled.buffer(5);
            buf.writeInt(1);
            buf.writeByte(3);
        return this.encrypt(buf);
    }
}
