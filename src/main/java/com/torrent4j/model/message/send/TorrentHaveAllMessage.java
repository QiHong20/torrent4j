package com.torrent4j.model.message.send;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TorrentHaveAllMessage extends TorrentMessage {


    public TorrentHaveAllMessage(Peer peer) {
        super(peer, PeerMessageTypeEnum.HAVE_ALL);
    }

    @Override
    public ByteBuf toMessage() {

        ByteBuf buf = Unpooled.buffer(5);
            buf.writeInt(1);
            buf.writeByte(14);
            return this.encrypt(buf);

    }
}
