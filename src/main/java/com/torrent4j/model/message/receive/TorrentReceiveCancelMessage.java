package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.utils.ByteUtils;
import lombok.Getter;

import java.util.Arrays;

public class TorrentReceiveCancelMessage extends TorrentReceiveMessage {
    @Getter
    private final int pieceIndex;

    @Getter
    private final int blockOffset;
    @Getter
    private final int blockLength;

    public TorrentReceiveCancelMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.CANCEL, payload);
        byte[] decrypt = this.decrypt(payload);
        this.pieceIndex = ByteUtils.bytes2Int(Arrays.copyOfRange(decrypt, 0, 4));
        this.blockOffset = ByteUtils.bytes2Int(Arrays.copyOfRange(decrypt, 4, 8));
        this.blockLength = ByteUtils.bytes2Int(Arrays.copyOfRange(decrypt, 8, 12));
    }
}
