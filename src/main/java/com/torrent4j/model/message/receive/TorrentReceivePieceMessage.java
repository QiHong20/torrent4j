package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;

import java.util.Arrays;

public class TorrentReceivePieceMessage extends TorrentReceiveMessage {
    @Getter
    private final int pieceIndex;
    @Getter
    private final int blockOffset;
    @Getter
    private final byte[] blockData;


    public TorrentReceivePieceMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.PIECE, payload);
        //TODO待验证加密模式
        if (this.isPlainText()) {
            byte[] bytes = Arrays.copyOfRange(payload, 0, 8);
            this.pieceIndex = ByteUtils.bytes2Int(Arrays.copyOfRange(bytes, 0, 4));
            this.blockOffset = ByteUtils.bytes2Int(Arrays.copyOfRange(bytes, 4, 8));
            this.blockData = Arrays.copyOfRange(payload, 8, payload.length);
        } else {
            byte[] decrypt = this.decrypt(payload);
            ByteBuf byteBuf = Unpooled.wrappedBuffer(decrypt);
            this.pieceIndex = byteBuf.readInt();
            this.blockOffset = byteBuf.readInt();
            this.blockData = new byte[byteBuf.readableBytes()];
            byteBuf.readBytes(this.blockData);
        }

    }
}
