package com.torrent4j.handler;

import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * 握手处理 <br>
 * 参考资料 https://www.bittorrent.org/beps/bep_0003.html
 */
@Slf4j
public class PeerHandshakeHandler extends ChannelInboundHandlerAdapter {
    private final byte[] peerId;
    //是否已发送握手消息
    private boolean handshakeSent = false;
    private boolean handshakeCompleted = false;


    public PeerHandshakeHandler(byte[] peerId) {
        this.peerId = peerId;
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        // 当作为客户端主动连接peer时，发送握手消息
        if (!handshakeSent) {
            this.sendHandshake(ctx);
            handshakeSent = true;
        }
        super.channelActive(ctx);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        ByteBuf buf = (ByteBuf) msg;
        if (!handshakeCompleted && buf.readableBytes() >= 68) {
            // 处理握手消息
            this.handleHandshake(ctx, buf);
            ctx.pipeline().addLast(new PeerMessageHandler());
            // 握手完成后，移除自己从pipeline
            ctx.pipeline().remove(this);
        } else if (handshakeCompleted) {
            ctx.pipeline().addLast(new PeerMessageHandler());
            // 握手完成后，移除自己从pipeline
            ctx.pipeline().remove(this);
        } else {
            // 数据不完整，等待更多数据
            buf.resetReaderIndex();
        }

    }

    /**
     * 发送握手信息
     * 参考资料 https://www.bittorrent.org/beps/bep_0003.html
     *
     * @param ctx
     */
    private void sendHandshake(ChannelHandlerContext ctx) {
        ByteBuf handshake = this.createHandshakeMessage(ctx);
        ctx.writeAndFlush(handshake);
        log.info("发送握手消息到: {}", ctx.channel().remoteAddress());
    }

    /**
     * 创建握手消息
     *
     * @param ctx
     * @return
     */
    private ByteBuf createHandshakeMessage(ChannelHandlerContext ctx) {
        ByteBuf buf = ctx.alloc().buffer(68);

        // 协议长度 (1字节)
        buf.writeByte(0x13);

        // 协议字符串 (19字节)
        buf.writeBytes("BitTorrent protocol".getBytes(StandardCharsets.US_ASCII));

        // 保留字节

        buf.writeBytes(this.createExtensionData(ctx));

        // Info hash (20字节)
        buf.writeBytes(PeerSessionManager.getInfoHash(ctx.channel()));

        // Peer ID (20字节)
        buf.writeBytes(peerId);
        log.info("发送握手消息: {}", ByteUtils.bytesToHexString(ByteUtils.byteBuf2Bytes(buf)));
        return buf;

    }

    /**
     * 创建扩展数据
     */
    private ByteBuf createExtensionData(ChannelHandlerContext ctx) {

        ByteBuf buf = ctx.alloc().buffer(8);
        byte[] reservedBytes = new byte[8];

        // 第5个字节（索引5）：设置第4位为1（0x10）表示支持扩展协议（BEP 10）
        //参考资料 https://www.bittorrent.org/beps/bep_0010.html
        // 这是Metadata交换的基础
        reservedBytes[5] |= 0x10;  // 二进制：00010000

        // 第7个字节（索引7）：设置第0位为1（0x01）表示支持DHT（BEP 5）
        // 参考资料 https://www.bittorrent.org/beps/bep_0005.html
        reservedBytes[7] |= 0x01;  // 二进制：00000001
        // Fast Extension（快速扩展）的主要目的是优化新加入的下载者（Peer）的下载启动速度，解决传统协议中“最初几分钟下载缓慢”的问题。
        // 参考资料 https://www.bittorrent.org/beps/bep_0006.html
        reservedBytes[7] |= 0x04;  // 二进制：00010000

        // 将字节数组写入ByteBuf
        buf.writeBytes(reservedBytes);

        return buf;
    }


    private void handleHandshake(ChannelHandlerContext ctx, ByteBuf buf) {
        buf.markReaderIndex();

        // 读取协议长度
        int protocolLength = buf.readByte() & 0xFF;

        if (protocolLength != 19) {
            log.info("无效的协议长度: {},,关闭连接", protocolLength);
            ctx.close();
            return;
        }

        // 读取协议字符串
        byte[] protocolBytes = new byte[19];
        buf.readBytes(protocolBytes);
        String protocol = new String(protocolBytes, StandardCharsets.US_ASCII);

        if (!"BitTorrent protocol".equals(protocol)) {
            log.info("不支持的协议: {},,关闭连接", protocol);
            ctx.close();
            return;
        }

        // 读取保留字
        byte[] extensionBytes = new byte[8];
        buf.readBytes(extensionBytes);
        log.info("对端的保留字节: {}", ByteUtils.bytesToHexString(extensionBytes));
        PeerSessionManager.initExtensionSupport(ctx.channel(), extensionBytes);


        // 读取对方的info hash (20字节)
        byte[] theirInfoHash = new byte[20];
        buf.readBytes(theirInfoHash);

        // 读取对方的peer id (20字节)
        byte[] theirPeerId = new byte[20];
        buf.readBytes(theirPeerId);
        //保存对方的peerId
        PeerSessionManager.getPeerSession(ctx.channel()).getPeer().setPeerId(theirPeerId);

        // 验证info hash是否匹配
        byte[] infoHash = PeerSessionManager.getInfoHash(ctx.channel());
        if (!Arrays.equals(infoHash, theirInfoHash)) {
            log.info("Info hash不匹配! 期望: {}, 实际: {}", ByteUtils.bytesToHexString(infoHash), ByteUtils.bytesToHexString(theirInfoHash));
            ctx.close();
            return;
        }

        log.info("握手成功! 协议: {}", protocol);
        log.info("对方Peer ID: {}", ByteUtils.bytesToHexString(theirPeerId));
        log.info("对方地址: {}", ctx.channel().remoteAddress());

        handshakeCompleted = true;

        // 如果是被动连接（对方先发送握手），需要回复握手
        if (!handshakeSent) {
            sendHandshake(ctx);
            handshakeSent = true;
        }

        //检测是否有torrentInfo的信息，没有则先请求metadata
//
//
//        // 发送bitfield消息（告诉对方我们拥有哪些分片）
//        sendBitfield(ctx);
//
//        // 发送interested消息（表示我们对对方的数据感兴趣）
//        sendInterested(ctx);
    }


    private void sendBitfield(ChannelHandlerContext ctx) {
        // 简化：发送空的bitfield（表示我们还没有任何分片）
// TODO       int pieceCount = metainfo.getPieceCount();
//        int byteCount = (pieceCount + 7) / 8;
//        byte[] bitfield = new byte[byteCount]; // 全0，表示没有分片
//
//        ByteBuf msg = ctx.alloc().buffer(5 + byteCount);
//        msg.writeInt(1 + byteCount); // 消息长度 (1 + bitfield长度)
//        msg.writeByte(5);            // bitfield消息类型
//        msg.writeBytes(bitfield);    // bitfield数据
//
//        ctx.writeAndFlush(msg);
//        log.info("发送bitfield消息");
    }

    private void sendInterested(ChannelHandlerContext ctx) {
        ByteBuf msg = ctx.alloc().buffer(5);
        msg.writeInt(1);  // 消息长度
        msg.writeByte(2); // interested消息类型
        ctx.writeAndFlush(msg);
        log.info("发送interested消息");
    }


    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.info("握手处理器异常: {}", cause.getMessage());
        cause.printStackTrace();
        ctx.close();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        log.info("连接关闭: {}", ctx.channel().remoteAddress());
        super.channelInactive(ctx);
    }
}
