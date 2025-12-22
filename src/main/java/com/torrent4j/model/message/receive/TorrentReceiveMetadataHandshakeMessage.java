package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.utils.ByteUtils;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TorrentReceiveMetadataHandshakeMessage extends TorrentReceiveMessage {

    @Getter
    private final byte[] handshakeData;

    public TorrentReceiveMetadataHandshakeMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION, payload);
        this.handshakeData = this.decrypt(payload);
        log.info("meta扩展消息：{}", ByteUtils.bytes2HexString(this.handshakeData));
//        this.handshakeData = payload;
    }


}
