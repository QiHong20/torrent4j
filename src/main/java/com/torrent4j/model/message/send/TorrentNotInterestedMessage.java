package com.torrent4j.model.message.send;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TorrentNotInterestedMessage extends TorrentMessage {


    public TorrentNotInterestedMessage(Peer peer) {
        super(peer, PeerMessageTypeEnum.NOT_INTERESTED);
    }

    @Override
    public ByteBuf toMessage() {
        ByteBuf buf = Unpooled.buffer(5);
        try {
            buf.writeInt(1);
            buf.writeByte(3);
        } catch (Exception e) {
            log.error("构建 not interested 请求失败", e);
            buf.release(); // 异常时释放 ByteBuf，避免内存泄漏
            throw new RuntimeException("Failed to create not interested request", e);
        }
        return this.encrypt(buf);
    }
}
