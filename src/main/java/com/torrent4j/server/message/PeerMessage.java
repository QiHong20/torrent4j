package com.torrent4j.server.message;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.model.message.send.TorrentMessage;
import io.netty.channel.Channel;
import lombok.Data;
import lombok.Getter;

@Data
public class PeerMessage {
    @Getter
    private final Peer peer;
    @Getter
    private final TorrentMessage torrentMessage;

    @Getter
    private final Channel channel;


    public PeerMessage(Peer peer, TorrentMessage torrentMessage, Channel channel) {
        this.peer = peer;
        this.torrentMessage = torrentMessage;
        this.channel = channel;
    }
}
