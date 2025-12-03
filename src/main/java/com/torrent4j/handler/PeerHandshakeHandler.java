package com.torrent4j.handler;

import com.torrent4j.manager.TorrentConfig;
import com.torrent4j.model.Metainfo;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class PeerHandshakeHandler extends ChannelInboundHandlerAdapter {
    private final Metainfo metainfo;
    private final byte[] peerId;
    private boolean handshakeSent = false;
    private boolean handshakeCompleted = false;

    public PeerHandshakeHandler(Metainfo metainfo) {
        this.metainfo = metainfo;
        this.peerId = TorrentConfig.getPeerId();
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        // 当作为客户端主动连接peer时，发送握手消息
        if (!handshakeSent) {
            sendHandshake(ctx);
            handshakeSent = true;
        }
        super.channelActive(ctx);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        ByteBuf buf = (ByteBuf) msg;

        try {
            if (!handshakeCompleted && buf.readableBytes() >= 68) {
                // 处理握手消息
                handleHandshake(ctx, buf);
            } else if (handshakeCompleted) {
                // 握手已完成，将消息传递给下一个handler
                ctx.fireChannelRead(msg);
            } else {
                // 数据不完整，等待更多数据
                buf.resetReaderIndex();
            }
        } finally {
            // 注意：这里不释放buf，因为可能需要传递给下一个handler
            if (handshakeCompleted) {
                // 握手完成后，移除自己从pipeline
                ctx.pipeline().remove(this);
            }
        }
    }

    private void sendHandshake(ChannelHandlerContext ctx) {
        ByteBuf handshake = createHandshakeMessage(ctx);
        ctx.writeAndFlush(handshake);
        System.out.println("发送握手消息到: " + ctx.channel().remoteAddress());
    }

    private ByteBuf createHandshakeMessage(ChannelHandlerContext ctx) {
        ByteBuf buf = ctx.alloc().buffer(68);

        try {
            // 协议长度 (1字节)
            buf.writeByte(19);

            // 协议字符串 (19字节)
            buf.writeBytes("BitTorrent protocol".getBytes(StandardCharsets.US_ASCII));

            // 保留字节 (8字节，全0)
            buf.writeBytes(new byte[8]);

            // Info hash (20字节)
            buf.writeBytes(metainfo.getInfoHash());

            // Peer ID (20字节)
            buf.writeBytes(peerId);

            return buf.retain(); // 保持引用，因为会被writeAndFlush释放
        } finally {
            buf.release(); // 释放原始引用
        }
    }

    private void handleHandshake(ChannelHandlerContext ctx, ByteBuf buf) {
        buf.markReaderIndex();

        // 读取协议长度
        int protocolLength = buf.readByte() & 0xFF;

        if (protocolLength != 19) {
            System.out.println("无效的协议长度: " + protocolLength);
            ctx.close();
            return;
        }

        // 读取协议字符串
        byte[] protocolBytes = new byte[19];
        buf.readBytes(protocolBytes);
        String protocol = new String(protocolBytes, StandardCharsets.US_ASCII);

        if (!"BitTorrent protocol".equals(protocol)) {
            System.out.println("不支持的协议: " + protocol);
            ctx.close();
            return;
        }

        // 跳过保留字节 (8字节)
        buf.skipBytes(8);

        // 读取对方的info hash (20字节)
        byte[] theirInfoHash = new byte[20];
        buf.readBytes(theirInfoHash);

        // 读取对方的peer id (20字节)
        byte[] theirPeerId = new byte[20];
        buf.readBytes(theirPeerId);

        // 验证info hash是否匹配
        if (!Arrays.equals(metainfo.getInfoHash(), theirInfoHash)) {
            System.out.println("Info hash不匹配! 期望: " + bytesToHex(metainfo.getInfoHash()) +
                    ", 实际: " + bytesToHex(theirInfoHash));
            ctx.close();
            return;
        }

        System.out.println("握手成功! 协议: " + protocol);
        System.out.println("对方Peer ID: " + new String(theirPeerId, StandardCharsets.US_ASCII));
        System.out.println("对方地址: " + ctx.channel().remoteAddress());

        handshakeCompleted = true;

        // 如果是被动连接（对方先发送握手），需要回复握手
        if (!handshakeSent) {
            sendHandshake(ctx);
            handshakeSent = true;
        }

        // 发送bitfield消息（告诉对方我们拥有哪些分片）
        sendBitfield(ctx);

        // 发送interested消息（表示我们对对方的数据感兴趣）
        sendInterested(ctx);
    }

    private void sendBitfield(ChannelHandlerContext ctx) {
        // 简化：发送空的bitfield（表示我们还没有任何分片）
        int pieceCount = metainfo.getPieceCount();
        int byteCount = (pieceCount + 7) / 8;
        byte[] bitfield = new byte[byteCount]; // 全0，表示没有分片

        ByteBuf msg = ctx.alloc().buffer(5 + byteCount);
        msg.writeInt(1 + byteCount); // 消息长度 (1 + bitfield长度)
        msg.writeByte(5);            // bitfield消息类型
        msg.writeBytes(bitfield);    // bitfield数据

        ctx.writeAndFlush(msg);
        System.out.println("发送bitfield消息");
    }

    private void sendInterested(ChannelHandlerContext ctx) {
        ByteBuf msg = ctx.alloc().buffer(5);
        msg.writeInt(1);  // 消息长度
        msg.writeByte(2); // interested消息类型
        ctx.writeAndFlush(msg);
        System.out.println("发送interested消息");
    }



    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        System.out.println("握手处理器异常: " + cause.getMessage());
        cause.printStackTrace();
        ctx.close();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        System.out.println("连接关闭: " + ctx.channel().remoteAddress());
        super.channelInactive(ctx);
    }
}
