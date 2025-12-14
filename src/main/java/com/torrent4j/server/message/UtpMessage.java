package com.torrent4j.server.message;

import com.torrent4j.utp.model.UtpPacket;
import io.netty.channel.Channel;
import lombok.Getter;

import java.net.InetSocketAddress;


public class UtpMessage {
    @Getter
    private final UtpPacket packet;
    @Getter
    private final InetSocketAddress sender;

    @Getter
    private final Channel channel;

    public UtpMessage(UtpPacket packet, Channel channel, InetSocketAddress sender) {
        this.packet = packet;
        this.channel = channel;
        this.sender = sender;
    }
}
