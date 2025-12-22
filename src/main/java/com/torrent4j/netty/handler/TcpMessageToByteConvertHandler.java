package com.torrent4j.netty.handler;

import com.torrent4j.server.message.PeerMessage;
import com.torrent4j.server.message.PeerOutGoingHandshakeMessage;
import com.torrent4j.utils.ByteUtils;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TcpMessageToByteConvertHandler extends ChannelDuplexHandler {
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        super.channelRead(ctx, msg);
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {

        if (msg instanceof PeerMessage peerMessage) {
//            super.write(ctx, peerMessage.getBuf(), promise);
            log.info("发送{}消息:{}", peerMessage.getTorrentMessage().getType().getChineseDesc(), ByteUtils.bytes2HexString(ByteUtils.byteBuf2Bytes(peerMessage.getTorrentMessage().toMessage())));
            super.write(ctx, peerMessage.getTorrentMessage().toMessage(), promise);
        } else if (msg instanceof PeerOutGoingHandshakeMessage peerOutGoingHandshakeMessage) {
            log.info("发送握手消息:{}", ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(peerOutGoingHandshakeMessage.getBuf())));
            super.write(ctx, peerOutGoingHandshakeMessage.getBuf(), promise);
        } else {
            super.write(ctx, msg, promise);
        }

    }

}

