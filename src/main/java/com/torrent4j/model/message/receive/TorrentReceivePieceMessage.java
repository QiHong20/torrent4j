package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;

public class TorrentReceivePieceMessage extends TorrentReceiveMessage {
    @Getter
    private final int pieceIndex;
    @Getter
    private final int blockOffset;
    @Getter
    private final byte[] blockData;

    @Override
    public String getChineseDesc() {
        return type.getChineseDesc() + ":pieceIndex:" + pieceIndex + ",blockIndex:" + blockOffset / (16 * 1024);
    }

    public TorrentReceivePieceMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.PIECE, payload);
        if (this.isPlainText()) {
            //明文好像和密文模式没啥区别？
            byte[] decrypt = this.decrypt(payload);
            ByteBuf byteBuf = Unpooled.wrappedBuffer(decrypt);
            this.pieceIndex = byteBuf.readInt();
            this.blockOffset = byteBuf.readInt();
            this.blockData = new byte[byteBuf.readableBytes()];
            byteBuf.readBytes(this.blockData);
            byteBuf.release();
        } else {
            byte[] decrypt = this.decrypt(payload);
            ByteBuf byteBuf = Unpooled.wrappedBuffer(decrypt);
            this.pieceIndex = byteBuf.readInt();
            this.blockOffset = byteBuf.readInt();
            this.blockData = new byte[byteBuf.readableBytes()];
            byteBuf.readBytes(this.blockData);
            byteBuf.release();
        }

    }
}
