package com.torrent4j.server;

import com.torrent4j.server.message.DhtReceivedMessage;
import com.torrent4j.server.message.PeerMessage;
import com.torrent4j.server.message.UtpMessage;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utp.model.UtpPacket;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.channel.socket.DatagramPacket;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class UdpMessageHandler extends ChannelDuplexHandler {
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof DatagramPacket packet) {
            try {
                // 1. 从 DatagramPacket 中获取数据（Netty 自动管理 ByteBuf，无复用污染）
                ByteBuf buf = packet.content();


//            InetSocketAddress sender = packet.sender();

                // 重要：先检查是否可读，再进行处理
                if (buf.readableBytes() == 0) {
                    return; // 空包直接返回
                }

                byte[] data = new byte[buf.readableBytes()];
                buf.readBytes(data); // 复制数据到字节数组（避免 ByteBuf 释放后失效）
                // 保存读取位置，以便回退
                buf.markReaderIndex();
                //判断是Dht数据包还是utp数据包
                if (data[0] == 'd') {
                    ctx.fireChannelRead(new DhtReceivedMessage(BEncodeParser.decode(data), packet.sender()));
                } else {
                    ctx.fireChannelRead(new UtpMessage(UtpPacket.deserialize(data), packet.sender()));
                }
            } catch (Exception e) {
                System.err.println("处理 DHT 数据包失败：" + e.getMessage());
            }
        }


    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        //判断消息类型
        //DHT消息(Bencode，直接发送
        //TODO Peer握手消息（第一个字节0x19,一共68字节），转成utp消息发送
        //TODO PEER消息(第一个字节为长度4字节，转成utp发送
        //如果是DatagramPacket 则直接发送
        log.info("发送数据包");
        if (msg instanceof DatagramPacket) {
            ctx.write(msg, promise);
        } else if (msg instanceof PeerMessage) {
            // TODO 包装tup消息
        }


    }

}

