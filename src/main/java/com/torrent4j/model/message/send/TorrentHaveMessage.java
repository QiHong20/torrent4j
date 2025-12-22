package com.torrent4j.model.message.send;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class TorrentHaveMessage extends TorrentMessage {

    private final int pieceIndex;

    public TorrentHaveMessage(Peer peer, int pieceIndex) {
        super(peer, PeerMessageTypeEnum.HAVE);
        this.pieceIndex = pieceIndex;
    }

    @Override
    public ByteBuf toMessage() {
        ByteBuf haveMsg = Unpooled.buffer(9);
        try {
            // 3. 写入协议头：4字节长度前缀（固定为5，因为 1字节类型 + 4字节索引 = 5）
            haveMsg.writeInt(5); // 大端序（Netty 默认大端，符合BT协议）

            // 4. 写入消息类型：Have 消息类型码为 4
            haveMsg.writeByte(4);
            // 5. 写入 Piece 索引（大端序，BT协议强制要求）
            haveMsg.writeInt(pieceIndex);
            return this.encrypt(haveMsg);
        } catch (Exception e) {
            // 异常时释放缓冲区，避免内存泄漏
            haveMsg.release();
            throw new RuntimeException("构建 Have 消息失败, Piece索引: " + pieceIndex, e);
        }
    }
}
