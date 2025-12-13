package com.torrent4j.netty.handler;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.utils.PeerMessageEncode;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.util.concurrent.ScheduledFuture;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 消息处理 <br>
 * 基础握手（BEP-3） ->扩展握手（协商 ut_metadata）→ 发送「Interested 消息→ 等待 P「Unchoke 消息」→ 检测是否需要发送Metadata 分片请求 → Peer 响应数据
 * 参考资料 https://www.bittorrent.org/beps/bep_0003.html
 */
@Slf4j
public class PeerMessageHandler extends SimpleChannelInboundHandler<ByteBuf> {


    private long lastLifeTime = System.currentTimeMillis();

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) throws Exception {
        // 检查是否有metadata没有则先请求metadata数据
        Peer peer = PeerSessionManager.getPeer(ctx.channel());

        if (!checkHaveMataData(peer)) {
            if (!peer.isSupportMetadataExtension()) {
                log.debug("对方不支持metadata扩展,关闭连接");
                ctx.close();
            }
        }


        //发送metadata扩展信息
        if (peer.isSupportMetadataExtension()) {
            // 发送metadata扩展信息
            ctx.write(PeerMessageEncode.createMetadataHandshakeMessage(peer));
            peer.metadataHandShakeSent();
        }
        peer.sendInitMessage();


        lastLifeTime = System.currentTimeMillis();
        ctx.flush();

        this.setTimer(ctx);

        super.handlerAdded(ctx);
    }

    /**
     * 设置定时任务
     */
    private void setTimer(ChannelHandlerContext ctx) {
        //添加定时任务。心跳及检测peer补充
        ScheduledFuture<?> timer = ctx.channel().eventLoop().scheduleAtFixedRate(() -> {
            Peer peer = PeerSessionManager.getPeer(ctx.channel());

            if (!ctx.channel().isActive()) {
                log.debug("peer:{}连接已关闭", peer.getIp());
                PeerSessionManager.getTimer(ctx.channel()).cancel(true);
                ctx.close();

                return;

            }
            boolean isWrite = false;

            if ((System.currentTimeMillis() - lastLifeTime) > 60 * 1000) {
                lastLifeTime = System.currentTimeMillis();
                ctx.write(PeerMessageEncode.createKeepAliveMessage());
                log.debug("发送 peer:{}心跳", peer.getIp());
                isWrite = true;
            }
            PieceManager pieceManager = peer.getPieceManager();

            //随机发送一个have
            Integer pieceIndex = pieceManager.getOneNotHavePieceIndex(peer);
            if (pieceIndex != null) {
                log.debug("发送peer :{},have: {}", peer.getIp(), pieceIndex);
                ctx.write(PeerMessageEncode.createHaveMessage(pieceIndex));
                isWrite = true;
            }

            //检测是否需要获取。

            peer.checkPieceBlockRequestTimeout();
            List<ByteBuf> requestPieceMessages = peer.getPieceManager().getRequestPieceMessages(peer);
            peer.addRequestData(requestPieceMessages);
            boolean pushed = peer.requestMorePiece();


            if (!pushed && isWrite) {
                ctx.flush();
            }


        }, 15, 15, TimeUnit.SECONDS);

        PeerSessionManager.setTimer(ctx.channel(), timer);
    }


    /**
     * 是否已有 metadata
     */
    private boolean checkHaveMataData(Peer peer) {
        return peer.getMetadataInfo() != null;
    }


    @Override
    protected void channelRead0(ChannelHandlerContext ctx, ByteBuf buf) {
        // 处理消息 消息从4字节开始
        //All later integers sent in the protocol are encoded as four bytes big-endian.
        //https://www.bittorrent.org/beps/bep_0003.html
        while (buf.readableBytes() >= 4) {
            buf.markReaderIndex();

//            byte[] lengthBytes=new byte[4];
//            buf.readBytes(lengthBytes);
//            log.debug("消息长度:{}", ByteUtils.bytesToHexString(lengthBytes));
//
//            int length= ByteUtils.bytes2Int(lengthBytes);

            // 读取消息长度
            int length = buf.readInt();

            if (length == 0) {
                // Keep-alive消息，忽略
                PeerSessionManager.getPeer(ctx.channel()).setLifeTime(System.currentTimeMillis());
                log.debug("收到peer:{} keep-alive消息", PeerSessionManager.getPeer(ctx.channel()).getIp());
                continue;
            }

            if (buf.readableBytes() < length) {
                // 数据不完整，重置并等待更多数据
                buf.resetReaderIndex();
                log.debug("复位后 buf 引用计数: {}", buf.refCnt()); // 打印计数
                break;
            }

            // 读取消息类型
            byte messageType = buf.readByte();
            byte[] payload = null;

            if (length > 1) {
                payload = new byte[length - 1];
                buf.readBytes(payload);
            }

            this.handleMessage(ctx, messageType, payload);
        }
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        peer.onDisconnect();
        super.channelInactive(ctx);
    }

    /**
     * 处理消息
     *
     * @param ctx
     * @param messageType
     * @param payload
     */
    private void handleMessage(ChannelHandlerContext ctx, byte messageType, byte[] payload) {

        Peer peer = PeerSessionManager.getPeer(ctx.channel());

        PeerMessageTypeEnum messageTypeEnum = PeerMessageTypeEnum.getByType(messageType);


        switch (messageTypeEnum) {
            case CHOKE -> peer.getPeerHandler().onChokeMessage();
            case UNCHOKE -> peer.getPeerHandler().onUnchokeMessage();
            case INTERESTED -> peer.getPeerHandler().onInterestedMessage();
            case NOT_INTERESTED -> peer.getPeerHandler().onNotInterestedMessage();
            case HAVE -> peer.getPeerHandler().onHaveMessage(payload);
            case BITFIELD -> peer.getPeerHandler().onBitfieldMessage(payload);
            case REQUEST -> peer.getPeerHandler().onRequestMessage(payload);
            case PIECE -> peer.getPeerHandler().onPieceMessage(payload);
            case CANCEL -> peer.getPeerHandler().onCancelMessage(payload);
            //Peers supporting the DHT set the last bit of the 8-byte reserved flags exchanged in the BitTorrent protocol handshake. Peer receiving a handshake indicating the remote peer supports the DHT should send a PORT message. It begins with byte 0x09 and has a two byte payload containing the UDP port of the DHT node in network byte order. Peers that receive this message should attempt to ping the node on the received port and IP address of the remote peer. If a response to the ping is recieved, the node should attempt to insert the new contact information into their routing table according to the usual rules.
            //https://www.bittorrent.org/beps/bep_0005.html#bittorrent-protocol-extension
            case PORT -> peer.getPeerHandler().onDhtPortMessage(payload);
            //https://www.bittorrent.org/beps/bep_0004.html
            case SUGGEST -> peer.getPeerHandler().onSuggestMessage(payload);
            //https://www.bittorrent.org/beps/bep_0006.html
            case HAVE_ALL -> peer.getPeerHandler().onHaveAllMessage();
            //https://www.bittorrent.org/beps/bep_0006.html
            case HAVE_NONE -> peer.getPeerHandler().onHaveNoneMessage();
            //      //https://www.bittorrent.org/beps/bep_0004.html
            case REJECT -> peer.getPeerHandler().onRejectMessage(payload);
            //https://www.bittorrent.org/beps/bep_0006.html
            //https://www.bittorrent.org/beps/bep_0004.html
            case ALLOWED_FAST -> peer.getPeerHandler().onAllowFastMessage(payload);
            //参考资料https://www.bittorrent.org/beps/bep_0010.html
            case METADATA_EXTENSION -> peer.getPeerHandler().onMetadataExtendMessage(payload);

            default -> log.error("未知消息类型: {}", messageType);
        }
    }




    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("error is ", cause);
        super.exceptionCaught(ctx, cause);
    }
}
