package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;

public class TorrentReceiveRequestMessage extends TorrentReceiveMessage {
    @Getter
    private final int pieceIndex;
    @Getter
    private final int blockOffset;
    @Getter
    private final int blockLength;

    public TorrentReceiveRequestMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.REQUEST, payload);

        byte[] decrypt = this.decrypt(payload);

        ByteBuf buf = Unpooled.wrappedBuffer(decrypt);
        this.pieceIndex = buf.readInt();
        this.blockOffset = buf.readInt();
        this.blockLength = buf.readInt();
        buf.release();
    }
}
