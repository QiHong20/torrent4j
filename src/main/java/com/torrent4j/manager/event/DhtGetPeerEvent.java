package com.torrent4j.manager.event;

import com.torrent4j.utils.ByteUtils;
import lombok.Getter;

public class DhtGetPeerEvent extends Event {

    private final byte[] infoHash;
    @Getter
    private final String ip;
    @Getter
    private final Integer port;

    public DhtGetPeerEvent(byte[] infoHash, String ip, Integer port) {
        this.ip = ip;
        this.port = port;
        this.infoHash = infoHash;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.DHT_GET_PEERS;
    }

    public String getInfoHash() {
        return ByteUtils.bytes2HexString(infoHash);
    }

    @Override
    public String toString() {
        return "DhtGetPeerEvent{" +
                "infoHash=" + ByteUtils.bytes2HexString(infoHash) +
                ", ip='" + ip + '\'' +
                ", port=" + port +
                '}';
    }
}
