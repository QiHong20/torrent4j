package com.torrent4j.server;

import com.torrent4j.server.message.PeerHandshakeMessage;
import com.torrent4j.server.message.PeerMessage;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TcpMessageHandler extends ChannelDuplexHandler {
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        super.channelRead(ctx, msg);
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {

        if (msg instanceof PeerMessage peerMessage) {
            super.write(ctx, peerMessage.getBuf(), promise);
        } else if (msg instanceof PeerHandshakeMessage peerHandshakeMessage) {
            super.write(ctx, peerHandshakeMessage.getBuf(), promise);
        } else {
            super.write(ctx, msg, promise);
        }

    }

}

