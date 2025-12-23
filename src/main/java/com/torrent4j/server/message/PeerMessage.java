package com.torrent4j.server.message;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.model.message.send.TorrentMessage;
import com.torrent4j.utp.model.UtpConnection;
import io.netty.channel.Channel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

@Data
public class PeerMessage {
    @Getter
    private final Peer peer;
    @Getter
    private final TorrentMessage torrentMessage;

    @Getter
    private final Channel channel;
    @Getter
    @Setter
    private UtpConnection utpConnection;


    public PeerMessage(Peer peer, TorrentMessage torrentMessage, Channel channel) {
        this.peer = peer;
        this.torrentMessage = torrentMessage;
        this.channel = channel;
    }
}
