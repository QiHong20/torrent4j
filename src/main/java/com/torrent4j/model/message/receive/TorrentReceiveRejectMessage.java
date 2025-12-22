package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;

public class TorrentReceiveRejectMessage extends TorrentReceiveMessage {
    @Getter
    private final int pieceIndex;
    @Getter
    private final int blockOffset;
    @Getter
    private final int blockLength;

    public TorrentReceiveRejectMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.REJECT, payload);


        ByteBuf byteBuf = Unpooled.wrappedBuffer(this.decrypt(payload));
        this.pieceIndex = byteBuf.readInt();
        this.blockOffset = byteBuf.readInt();
        this.blockLength = byteBuf.readInt();
        byteBuf.release();

    }
}
