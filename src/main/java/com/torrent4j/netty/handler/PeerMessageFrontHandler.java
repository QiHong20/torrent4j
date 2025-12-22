package com.torrent4j.netty.handler;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.model.message.TorrentKeepAliveMessage;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Slf4j
public class PeerMessageFrontHandler extends ByteToMessageDecoder {
    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {

        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        // 处理消息 消息从4字节开始
        //All later integers sent in the protocol are encoded as four bytes big-endian.
        //https://www.bittorrent.org/beps/bep_0003.html
        while (in.readableBytes() >= 4) {
            in.markReaderIndex();
            // 读取消息长度
            int length = in.readInt();

            if (length == 0) {
                // Keep-alive消息，忽略
                PeerSessionManager.getPeer(ctx.channel()).onHeartBeat();
                log.debug("收到peer:{} keep-alive消息", PeerSessionManager.getPeer(ctx.channel()).getIp());

                out.add(new TorrentKeepAliveMessage(peer));
                continue;
            }

            if (in.readableBytes() < length) {
                // 数据不完整，重置并等待更多数据
                in.resetReaderIndex();
                log.debug("复位后 in 引用计数: {}", in.refCnt()); // 打印计数
                break;
            }

            // 读取消息类型
            byte messageType = in.readByte();
            byte[] payload = null;

            if (length > 1) {
                payload = new byte[length - 1];
                in.readBytes(payload);
            }

            log.debug("收到peer:{} {}消息", PeerSessionManager.getPeer(ctx.channel()).getIp(), messageType);
            //处理RC4解密

            peer.onMessage(messageType, payload);
//            PeerMessageTypeEnum messageTypeEnum = PeerMessageTypeEnum.getByType(messageType);
//            switch (messageTypeEnum) {
//                case CHOKE-> out.add(new TorrentChokeMessage(peer));
//
//            }


        }


    }
}
