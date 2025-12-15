package com.torrent4j.server.message;

import com.torrent4j.dht.model.Peer;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import lombok.Data;
import lombok.Getter;

@Data
public class PeerMessage {
    @Getter
    private final Peer peer;
    @Getter
    private final ByteBuf buf;

    @Getter
    private final Channel channel;


    public PeerMessage(Peer peer, ByteBuf buf, Channel channel) {
        this.peer = peer;
        this.buf = buf;
        this.channel = channel;
    }
}
