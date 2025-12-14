package com.torrent4j.server;

import com.torrent4j.server.message.DhtReceivedMessage;
import com.torrent4j.server.message.UtpMessage;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utp.model.UtpPacket;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;

public class TcpDecodeHandler extends SimpleChannelInboundHandler<DatagramPacket> {


    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket packet) throws Exception {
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
                ctx.fireChannelRead(new UtpMessage(UtpPacket.decode(data), ctx.channel(), packet.sender()));
            }
        } catch (Exception e) {
            System.err.println("处理 DHT 数据包失败：" + e.getMessage());
        }
    }


}

