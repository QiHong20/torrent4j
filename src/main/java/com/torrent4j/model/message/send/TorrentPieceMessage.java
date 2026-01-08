package com.torrent4j.model.message.send;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;

public class TorrentPieceMessage extends TorrentMessage {

    @Getter
    private final int pieceIndex;
    private final int blockOffset;
    private final byte[] blockData;

    public TorrentPieceMessage(Peer peer, int pieceIndex, int blockOffset, byte[] blockData) {
        super(peer, PeerMessageTypeEnum.PIECE);
        this.pieceIndex = pieceIndex;
        this.blockOffset = blockOffset;
        this.blockData = blockData;
    }

    @Override
    public String getChineseDesc() {
        return type.getChineseDesc() + ":pieceIndex:" + pieceIndex + ",blockIndex:" + blockOffset / (16 * 1024);
    }

    @Override
    public ByteBuf toMessage() {
        ByteBuf encrypt = this.encrypt(Unpooled.buffer(4 + 1 + 4 + 4)
                .writeInt(blockData.length + 9)
                .writeByte(7)
                .writeInt(pieceIndex)
                .writeInt(blockOffset));
        if (isRc4()) {
            ByteBuf buffer = Unpooled.buffer(4 + 1 + 4 + 4 + blockData.length);
            buffer.writeBytes(encrypt);

            buffer.writeBytes(this.encrypt(blockData));
            return buffer;
        } else {
            ByteBuf buffer = Unpooled.buffer(4 + 1 + 4 + 4 + blockData.length);
            buffer.writeBytes(encrypt);
            buffer.writeBytes(blockData);
            return buffer;
        }

    }
}
