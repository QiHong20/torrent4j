package com.torrent4j.netty.handler;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.model.MseHandshakeMessage;
import com.torrent4j.server.message.PeerMessage;
import com.torrent4j.server.message.PeerOutGoingHandshakeMessage;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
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


        try {
            if (msg instanceof PeerMessage peerMessage) {
//            super.write(ctx, peerMessage.getBuf(), promise);
                ByteBuf message = peerMessage.getTorrentMessage().toMessage();
                log.debug("发送{}消息:{}", peerMessage.getTorrentMessage().getType().getChineseDesc(), ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(message)));
                super.write(ctx, message, promise);
            } else if (msg instanceof PeerOutGoingHandshakeMessage peerOutGoingHandshakeMessage) {
                log.debug("发送握手消息:{}", ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(peerOutGoingHandshakeMessage.getBuf())));
                super.write(ctx, peerOutGoingHandshakeMessage.getBuf(), promise);
            } else if (msg instanceof MseHandshakeMessage mseHandshakeMessage) {
                log.debug("发送mse握手消息:{}", ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(mseHandshakeMessage.getBuf())));
                super.write(ctx, mseHandshakeMessage.getBuf(), promise);
            } else {
                super.write(ctx, msg, promise);
            }
        } catch (Exception e) {
            log.error("error is ", e);
        }

    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        super.channelInactive(ctx);
        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        if (peer != null) {
            peer.onDisconnect();
        }
    }
}

