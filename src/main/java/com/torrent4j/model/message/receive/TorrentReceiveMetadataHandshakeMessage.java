package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TorrentReceiveMetadataHandshakeMessage extends TorrentReceiveMessage {

    @Getter
    private final byte[] handshakeData;

    @Override
    public String getChineseDesc() {
        return super.getChineseDesc() + "[握手]";
    }

    public TorrentReceiveMetadataHandshakeMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION, payload);
        this.handshakeData = this.decrypt(payload);
//        log.debug("meta扩展消息：{}", ByteUtils.bytes2HexString(this.handshakeData));
//        this.handshakeData = payload;
    }


}
