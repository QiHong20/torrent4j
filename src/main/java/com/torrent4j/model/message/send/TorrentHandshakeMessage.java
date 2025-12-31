package com.torrent4j.model.message.send;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;

@Slf4j
public class TorrentHandshakeMessage extends TorrentMessage {

    private final byte[] peerId;


    public TorrentHandshakeMessage(Peer peer, byte[] peerId) {
        super(peer, PeerMessageTypeEnum.HandShake);
        this.peerId = peerId;
    }

    @Override
    public ByteBuf toMessage() {
        ByteBuf buf = Unpooled.buffer(68);

        // 协议长度 (1字节)
        buf.writeByte(0x13);

        // 协议字符串 (19字节)
        buf.writeBytes("BitTorrent protocol".getBytes(StandardCharsets.US_ASCII));

        // 保留字节

        ByteBuf extensionData = createExtensionData();
        buf.writeBytes(extensionData);
        extensionData.release();

        // Info hash (20字节)
//        buf.writeBytes(peer.getFileNodeId());
        buf.writeBytes(peer.getFileNodeId());

        // Peer ID (20字节) (nodeId
//        buf.writeBytes(peer.getTask().getTaskManager().getDhtManager().getNodeId());
        buf.writeBytes(peerId);
        log.debug("发送握手消息: {}", ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(buf)));
        return this.encrypt(buf);
    }

    /**
     * 创建扩展数据
     */
    private static ByteBuf createExtensionData() {

        ByteBuf buf = Unpooled.buffer(8);
        byte[] reserved = new byte[8];

        // 第5个字节（索引5）：设置第4位为1（0x10）表示支持扩展协议（BEP 10）
        //参考资料 https://www.bittorrent.org/beps/bep_0010.html
        // 这是Metadata交换的基础
        reserved[5] |= 0x10;  // 二进制：00010000

        // 第7个字节（索引7）：设置第0位为1（0x01）表示支持DHT（BEP 5）
        // 参考资料 https://www.bittorrent.org/beps/bep_0005.html
        reserved[7] |= 0x01;  // 二进制：00000001
        // Fast Extension（快速扩展）的主要目的是优化新加入的下载者（Peer）的下载启动速度，解决传统协议中“最初几分钟下载缓慢”的问题。
        // 参考资料 https://www.bittorrent.org/beps/bep_0006.html
        reserved[7] |= 0x04;  // 二进制：00010000

//TODO        reserved[5] |= 0x08;
        // 将字节数组写入ByteBuf
        buf.writeBytes(reserved);


        return buf;
    }
}
