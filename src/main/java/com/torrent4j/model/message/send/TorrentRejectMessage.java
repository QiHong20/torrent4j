package com.torrent4j.model.message.send;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;

public class TorrentRejectMessage extends TorrentMessage {

    @Getter
    private final int pieceIndex;
    @Getter
    private final int blockOffset;
    @Getter
    private final int blockLength;

    /**
     * 构建 BT Type=6（Request）请求 Piece Block 的消息
     * 严格遵循 BEP-0003 规范：https://www.bittorrent.org/beps/bep_0003.html
     *
     * @param pieceIndex  请求的 Piece 索引（从 0 开始）
     * @param blockOffset
     * @param blockLength
     * @throws IllegalArgumentException 非法参数时抛出
     */
    public TorrentRejectMessage(Peer peer, int pieceIndex, int blockOffset, int blockLength) {
        super(peer, PeerMessageTypeEnum.REJECT);
        this.pieceIndex = pieceIndex;
        this.blockOffset = blockOffset;
        this.blockLength = blockLength;


    }


    @Override
    public String getChineseDesc() {
        return String.format("%s[%d:%d]", type.getChineseDesc(), pieceIndex, blockOffset / (16 * 1024));
    }

    @Override
    public ByteBuf toMessage() {
        // ========== 3. 构建 Request 消息（严格遵循 BEP-0003 规范） ==========
        // Request 消息总长度：4字节长度前缀 + 1字节ID + 4字节index + 4字节begin + 4字节length = 17字节
        ByteBuf requestBuf = Unpooled.buffer(17);
        // 3.1 写入长度前缀（固定为 13，即 ID+负载的总长度：1+4+4+4=13）
        requestBuf.writeInt(13);
        requestBuf.writeByte(16);
        // 3.3 写入 Piece 索引（大端序）
        requestBuf.writeInt(pieceIndex);
        // 3.4 写入 Block 偏移（begin，大端序）
        requestBuf.writeInt(blockOffset);
        // 3.5 写入 Block 长度（大端序）
        requestBuf.writeInt(blockLength);
        return this.encrypt(requestBuf);
    }
}
