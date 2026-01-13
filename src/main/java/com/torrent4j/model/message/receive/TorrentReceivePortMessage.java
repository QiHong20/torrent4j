package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.ByteUtils;
import lombok.Getter;

public class TorrentReceivePortMessage extends TorrentReceiveMessage {
    @Getter
    private final int port;

    @Override
    public String getChineseDesc() {
        return super.getChineseDesc() + ":" + port;
    }

    public TorrentReceivePortMessage(Peer peer, byte[] payload) {

        super(peer, PeerMessageTypeEnum.PORT, payload);
        byte[] decrypt = this.decrypt(payload);
        this.port = ByteUtils.bytes2Int(decrypt) & 0xffff;
    }
}
