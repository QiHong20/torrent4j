package com.torrent4j.manager.event;

import com.torrent4j.utils.ByteUtils;
import lombok.Getter;

public class DhtOnAnnounceRequestEvent extends Event {

    private final byte[] infoHash;
    @Getter
    private final String ip;
    @Getter
    private final Integer port;

    public DhtOnAnnounceRequestEvent(byte[] infoHash, String ip, Integer port) {
        this.ip = ip;
        this.port = port;
        this.infoHash = infoHash;
    }

    public String getInfoHash() {
        return ByteUtils.bytes2HexString(infoHash);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.DHT_ANNOUNCE;
    }

    @Override
    public String toString() {
        return "DhtAnnounceEvent{" +
                "infoHash=" + ByteUtils.bytes2HexString(infoHash) +
                ", ip='" + ip + '\'' +
                ", port=" + port +
                '}';
    }
}
