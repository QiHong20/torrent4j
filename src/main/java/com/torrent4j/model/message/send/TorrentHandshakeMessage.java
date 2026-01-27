package com.torrent4j.model.message.send;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.PeerMessageEncode;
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

    public static void main(String[] args) {
        byte[] bytes = "BitTorrent protocol".getBytes(StandardCharsets.US_ASCII);
        System.out.println(ByteUtils.bytes2HexString(bytes));
    }

    @Override
    public ByteBuf toMessage() {
        ByteBuf buf = Unpooled.buffer(68);

        // 协议长度 (1字节)
        buf.writeByte(0x13);

        // 协议字符串 (19字节)
        buf.writeBytes("BitTorrent protocol".getBytes(StandardCharsets.US_ASCII));

        // 保留字节

        ByteBuf extensionData = PeerMessageEncode.createExtensionData();
        buf.writeBytes(extensionData);
        extensionData.release();

        // Info hash (20字节)
//        buf.writeBytes(peer.getFileNodeId());
        buf.writeBytes(peer.getFileNodeId());

        // Peer ID (20字节) (nodeId
//        buf.writeBytes(peer.getTask().getTaskManager().getDhtManager().getNodeId());
        buf.writeBytes(peerId);
        return this.encrypt(buf);
    }


}
