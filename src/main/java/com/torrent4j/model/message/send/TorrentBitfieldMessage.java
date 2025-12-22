package com.torrent4j.model.message.send;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.manager.PieceManager;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * 创建 Bitfield 消息（BT 协议标准格式）
 *
 * @return 符合 BT 协议的 Bitfield 消息 ByteBuf
 */
public class TorrentBitfieldMessage extends TorrentMessage {

    public TorrentBitfieldMessage(Peer peer) {
        super(peer, PeerMessageTypeEnum.BITFIELD);
    }

    @Override
    public ByteBuf toMessage() {

        PieceManager pieceManager = peer.getTask().getPieceManager();
        // 1. 核心参数计算
        int totalPieceCount = pieceManager.getMetadataInfo().getPieceCount(); // 总 Piece 数（BitSet 的大小）
        int bitfieldByteLen = (totalPieceCount + 7) / 8; // 位图字节数（向上取整）
        int messageBodyLen = 1 + bitfieldByteLen; // 消息体长度 = 类型字节(1) + 位图字节数
        int totalMsgLen = 4 + messageBodyLen; // 总消息长度 = 长度前缀(4) + 消息体长度

        // 2. 初始化 ByteBuf（池化内存，减少GC）
        ByteBuf bitfieldBuf = Unpooled.buffer(totalMsgLen);

        // 3. 写入长度前缀（4字节，大端序，BT协议硬性要求）
        bitfieldBuf.writeInt(messageBodyLen);

        // 4. 写入消息类型（1字节，Bitfield固定为5）
        bitfieldBuf.writeByte(5);

        // 5. 写入位图数据（核心：位序转换，bit7对应小索引Piece）
        byte[] bitfieldBytes = new byte[bitfieldByteLen];
        for (int pieceIndex = 0; pieceIndex < totalPieceCount; pieceIndex++) {
            // 仅处理已完成的 Piece
            if (pieceManager.getHavePieces().get(pieceIndex)) {
                int byteIdx = pieceIndex / 8; // 定位到对应的字节
                int bitIdx = 7 - (pieceIndex % 8); // 关键：bit7对应小索引，bit0对应大索引
                bitfieldBytes[byteIdx] |= (byte) (1 << bitIdx); // 将该位设为1
            }
        }
        bitfieldBuf.writeBytes(bitfieldBytes);
        return this.encrypt(bitfieldBuf);
    }
}
