package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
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

    @Override
    public String getChineseDesc() {
        return String.format("%s[%d:%d]", type.getChineseDesc(), pieceIndex, blockOffset / (16 * 1024));
    }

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
