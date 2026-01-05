package com.torrent4j.model.message.send;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.TorrentUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;

public class TorrentRequestMessage extends TorrentMessage {

    @Getter
    private final int pieceIndex;
    @Getter
    private final int blockIndex;
    private final long totalLength;
    private final int pieceLength;

    /**
     * 构建 BT Type=6（Request）请求 Piece Block 的消息
     * 严格遵循 BEP-0003 规范：https://www.bittorrent.org/beps/bep_0003.html
     *
     * @param pieceIndex  请求的 Piece 索引（从 0 开始）
     * @param blockIndex  请求的 Block 在 Piece 内的索引（从 0 开始）
     * @param totalLength 整个文件的总长度（字节），用于计算最后一个 Piece 的实际大小
     * @param pieceLength Metadata 中定义的单个 Piece 长度（字节，通常为 16KB 整数倍）
     * @return 符合 BT 协议的 Request 消息 ByteBuf（大端序，池化缓冲区）
     * @throws IllegalArgumentException 非法参数时抛出
     */
    public TorrentRequestMessage(Peer peer, int pieceIndex, int blockIndex, long totalLength, int pieceLength) {
        super(peer, PeerMessageTypeEnum.REQUEST);
        this.pieceIndex = pieceIndex;
        this.blockIndex = blockIndex;
        this.totalLength = totalLength;
        this.pieceLength = pieceLength;
        // ========== 1. 前置参数校验 ==========
        // 基础边界校验
        if (pieceIndex < 0) {
            throw new IllegalArgumentException("Piece 索引不能为负数: " + pieceIndex);
        }
        if (blockIndex < 0) {
            throw new IllegalArgumentException("Block 索引不能为空且不能为负数: " + blockIndex);
        }
        if (pieceLength <= 0) {
            throw new IllegalArgumentException("Piece 长度必须大于 0: " + pieceLength);
        }
        if (totalLength < 0) {
            throw new IllegalArgumentException("文件总长度不能为负数: " + totalLength);
        }

    }


    @Override
    public String getChineseDesc() {
        return String.format("%s,分片[%d:%d]", type.getChineseDesc(), pieceIndex, blockIndex);
    }

    @Override
    public ByteBuf toMessage() {

        // 校验 Piece 索引是否超出范围
        long totalPieces = (totalLength + pieceLength - 1) / pieceLength; // 总 Piece 数（向上取整）
        if (pieceIndex >= totalPieces) {
            throw new IllegalArgumentException(
                    String.format("Piece 索引超出范围: 当前索引=%d, 总 Piece 数=%d", pieceIndex, totalPieces)
            );
        }

        // ========== 2. 计算 Block 核心参数 ==========
        final int DEFAULT_BLOCK_SIZE = 16 * 1024; // BT 协议默认 Block 大小 16KB
        // 计算当前 Piece 的实际长度（最后一个 Piece 可能小于定义的 pieceLength）
        long currentPieceActualLength = TorrentUtils.calculatePieceActualLength(pieceIndex, pieceLength, totalLength);
        // 计算 Block 在 Piece 内的字节偏移（begin）
        int blockBeginOffset = blockIndex * DEFAULT_BLOCK_SIZE;
        // 计算当前 Block 的长度（最后一个 Block 可能小于 16KB）
        int blockLength = TorrentUtils.calculateBlockLength(blockBeginOffset, DEFAULT_BLOCK_SIZE, currentPieceActualLength);

        // 校验 Block 索引是否超出当前 Piece 的 Block 总数
        int maxBlockIndex = (int) ((currentPieceActualLength + DEFAULT_BLOCK_SIZE - 1) / DEFAULT_BLOCK_SIZE) - 1;
        if (blockIndex > maxBlockIndex) {
            throw new IllegalArgumentException(
                    String.format("Block 索引超出当前 Piece 范围: Piece=%d, Block索引=%d, 最大Block索引=%d",
                            pieceIndex, blockIndex, maxBlockIndex)
            );
        }

        // ========== 3. 构建 Request 消息（严格遵循 BEP-0003 规范） ==========
        // Request 消息总长度：4字节长度前缀 + 1字节ID + 4字节index + 4字节begin + 4字节length = 17字节
        ByteBuf requestBuf = Unpooled.buffer(17);

        // 3.1 写入长度前缀（固定为 13，即 ID+负载的总长度：1+4+4+4=13）
        requestBuf.writeInt(13);
        // 3.2 写入消息 ID（固定为 6，Type=6）
        requestBuf.writeByte(6);
        // 3.3 写入 Piece 索引（大端序）
        requestBuf.writeInt(pieceIndex);
        // 3.4 写入 Block 偏移（begin，大端序）
        requestBuf.writeInt(blockBeginOffset);
        // 3.5 写入 Block 长度（大端序）
        requestBuf.writeInt(blockLength);

        return this.encrypt(requestBuf);
    }
}
