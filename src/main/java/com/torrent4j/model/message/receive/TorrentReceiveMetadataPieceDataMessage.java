package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import lombok.Getter;

public class TorrentReceiveMetadataPieceDataMessage extends TorrentReceiveMessage {
    @Getter
    private final DictBEncodeElement infoMap;
    @Getter
    private final Integer msgType;
    @Getter
    private final Integer pieceIndex;

    @Override
    public String getChineseDesc() {
        return super.getChineseDesc() + "[piece data]";
    }

    public TorrentReceiveMetadataPieceDataMessage(Peer peer, byte[] bytes, DictBEncodeElement infoMap, Integer msgType, Integer pieceIndex) {


        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION, bytes);
        this.infoMap = infoMap;
        this.msgType = msgType;
        this.pieceIndex = pieceIndex;

    }
}
