package com.torrent4j.handler;

import com.torrent4j.contants.MetadataExtendContants;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.PeerMessageEncode;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.util.concurrent.ScheduledFuture;
import lombok.extern.slf4j.Slf4j;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 消息处理 <br>
 * 基础握手（BEP-3） ->扩展握手（协商 ut_metadata）→ 发送「Interested 消息→ 等待 P「Unchoke 消息」→ 检测是否需要发送Metadata 分片请求 → Peer 响应数据
 * 参考资料 https://www.bittorrent.org/beps/bep_0003.html
 */
@Slf4j
public class PeerMessageHandler extends SimpleChannelInboundHandler<ByteBuf> {

    private final AtomicInteger metadataHandshakeCount = new AtomicInteger(0);

    private boolean metadataHandshakeCompleted = false;

    private long lastLifeTime = System.currentTimeMillis();
    // 缓存请求数据
    private List<ByteBuf> cachedRequestDataList = new ArrayList<>();

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) throws Exception {
        // 检查是否有metadata没有则先请求metadata数据
        if (!checkHaveMataData()) {
            if (!PeerSessionManager.isSupportMetadataExtension(ctx.channel())) {
                log.debug("对方不支持metadata扩展,关闭连接");
                ctx.close();
            }
        }


        //发送metadata扩展信息
        if (PeerSessionManager.isSupportMetadataExtension(ctx.channel())) {
            // 发送metadata扩展信息
            ctx.write(PeerMessageEncode.createMetadataHandshakeMessage(ctx));
            metadataHandshakeCount.incrementAndGet();
        }
        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        peer.sendInitMessage();


        lastLifeTime = System.currentTimeMillis();
        ctx.flush();

        setTimer(ctx);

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
            if (requestPieceMessages != null) {
                cachedRequestDataList.addAll(requestPieceMessages);
            }

            boolean pushed = PeerMessageHandler.this.pushNewRequestPieceMessage(ctx);


            if (!pushed && isWrite) {
                ctx.flush();
            }


        }, 15, 15, TimeUnit.SECONDS);

        PeerSessionManager.setTimer(ctx.channel(), timer);
    }

    /**
     * 检测是否需要修改非阻塞和感兴趣
     */
    private void checkAndSetStatus(ChannelHandlerContext ctx) {
        if (!(metadataHandshakeCount.incrementAndGet() >= 2)) {
            return;
        }
        Peer peer = PeerSessionManager.getPeer(ctx.channel());

        metadataHandshakeCompleted = true;
        peer.metadataHandShakeDone();


        peer.sendInitMessage();


        if (peer.getMetaInfo() == null) {

            List<ByteBuf> requestMetadataPieceMessages = peer.getMetadataPieceManager().getRequestMetadataPieceMessages(peer);

            for (ByteBuf byteBuf : requestMetadataPieceMessages) {
                ctx.write(byteBuf);
            }
            ctx.flush();
        }


    }


    /**
     * 是否已有 metadata
     *
     * @return
     */
    private boolean checkHaveMataData() {
        return false;
    }


    @Override
    protected void channelRead0(ChannelHandlerContext ctx, ByteBuf buf) throws Exception {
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
        //0 - choke 0 - 阻塞
        //1 - unchoke 1-不累
        //2 - interested 2 - 感兴趣
        //3 - not interested 3 - 不感兴趣
        //4 - have 有
        //5 - bitfield 5 - 位域
        //6 - request 请求
        //7 - piece 块
        //8 - cancel 8 - 取消
        Peer peer = PeerSessionManager.getPeer(ctx.channel());

        switch (messageType) {
            // choke
            case 0 -> {
                log.debug("收到peer:{} Choke消息,节点阻塞", peer.getIp());
//                pieceManager.onChoked();
                PeerSessionManager.getPeer(ctx.channel()).getPeerSessionInfo().setIsChoked(true);
            }
            // unchoke
            case 1 -> {
                log.debug("收到peer:{} Unchoke消息, 节点非阻塞", peer.getIp());
                PeerSessionManager.getPeer(ctx.channel()).getPeerSessionInfo().setIsChoked(false);
//                if (!this.metadataHandshakeCompleted) {
//                    ctx.write(PeerMessage.createMetadataHandshakeMessage(ctx));
//                }


                //尝试请求
                this.pushNewRequestPieceMessage(ctx);

            }
            // interested
            case 2 -> {
                log.debug("收到peer:{} Interested消息", peer.getIp());
                peer.getPeerSessionInfo().setIsInterested(true);
            }
            // not interested
            case 3 -> {
                log.debug("收到peer:{} NotInterested消息", peer.getIp());
                PeerSessionManager.getPeer(ctx.channel()).getPeerSessionInfo().setIsInterested(false);
            }
            // have
            case 4 -> {
                int pieceIndex = ByteBuffer.wrap(payload).getInt();
                log.debug("收到peer:{} Have 消息: {}", peer.getIp(), pieceIndex);
                peer.markPieceAvailable(pieceIndex);
                peer.sendInitMessage();
            }
            // bitfield
            case 5 -> {
                log.debug("收到peer:{} Bitfield消息", peer.getIp());
                peer.setBitfield(payload);
                peer.initHavePieces();
                peer.sendInitMessage();
            }
            //request 6 - 请求
            case 6 -> {
                log.debug("收到peer:{} request消息", peer.getIp());
                peer.handleRequestPieceMessage(payload);


            }
            // piece 7
            case 7 -> {
                log.debug("收到peer:{} piece数据消息", peer.getIp());
                this.handlePieceMessage(ctx, payload);
                this.pushNewRequestPieceMessage(ctx);
            }
            //cancel 8
            case 8 -> {
                log.debug("收到peer:{} cancel消息", peer.getIp());
                //TODO 取消上传队列中的piece
            }
            //Peers supporting the DHT set the last bit of the 8-byte reserved flags exchanged in the BitTorrent protocol handshake. Peer receiving a handshake indicating the remote peer supports the DHT should send a PORT message. It begins with byte 0x09 and has a two byte payload containing the UDP port of the DHT node in network byte order. Peers that receive this message should attempt to ping the node on the received port and IP address of the remote peer. If a response to the ping is recieved, the node should attempt to insert the new contact information into their routing table according to the usual rules.
            //https://www.bittorrent.org/beps/bep_0005.html#bittorrent-protocol-extension
            case 9 -> {

                int port = ByteUtils.bytes2Int(payload) & 0xffff;
                log.debug("收到peer:{} DhtPort  message:{}", peer.getIp(), port);
                peer.onDhtPortMessage(port);
            }
            //suggest
            //https://www.bittorrent.org/beps/bep_0004.html
            case 13 -> {

                ByteBuffer buffer = ByteBuffer.wrap(payload)
                        .order(ByteOrder.BIG_ENDIAN);
                int pieceIndex = buffer.getInt();  // 读取 4 字节 → pieceIndex
                log.debug("收到peer:{} suggest消息，推荐的pieceIndex:{}", peer.getIp(), pieceIndex);
                //TODO 提高优先级

            }
            //https://www.bittorrent.org/beps/bep_0006.html
            case 14 -> {
                PeerSessionManager.getPeer(ctx.channel()).getFastExtendedInfo().setHaveAll(true);
                log.debug("收到peer:{}Have All消息", peer.getIp());
            }
            //https://www.bittorrent.org/beps/bep_0006.html
            //have none
            case 15 -> {
                PeerSessionManager.getPeer(ctx.channel()).getFastExtendedInfo().setHaveNone(true);
                log.debug("收到peer:{} Have None消息", peer.getIp());
            }
            case 16 -> {
                //https://www.bittorrent.org/beps/bep_0004.html
                // 1. 封装 ByteBuffer，指定大端序（BT 协议强制）
                ByteBuffer buffer = ByteBuffer.wrap(payload)
                        .order(ByteOrder.BIG_ENDIAN);
                int pieceIndex = buffer.getInt();  // 读取 4 字节 → pieceIndex
                int blockOffset = buffer.getInt();  // 读取 4 字节 → blockIndex（偏移量）
                int length = buffer.getInt();      // 读取 4 字节 → 块长度

                log.debug("收到peer:{} 拒绝请求 | pieceIndex={}, blockIndex={}, length={}", peer.getIp(), pieceIndex, blockOffset / length, length);
            }

            case 17 -> {
                //Allowed Fast
                //https://www.bittorrent.org/beps/bep_0006.html
                //https://www.bittorrent.org/beps/bep_0004.html
                log.debug("收到peer:{} 允许快速消息", peer.getIp());
            }


            case 20 -> {
                //扩展协议 metadata
                //参考资料https://www.bittorrent.org/beps/bep_0010.html
                int subType = payload[0];
                byte[] data = new byte[payload.length - 1];
                System.arraycopy(payload, 1, data, 0, data.length);
                switch (subType) {
                    // 0 = 扩展握手
                    case 0:
                        // 保存metadata握手信息
                        PeerSessionManager.handleMetadataHandShake(ctx.channel(), data);
                        if (!metadataHandshakeCompleted) {
                            if (PeerSessionManager.isSupportMetadataExtension(ctx.channel())) {
                                // 发送metadata扩展信息
                                ctx.write(PeerMessageEncode.createMetadataHandshakeMessage(ctx));
                            }
                        }
                        this.checkAndSetStatus(ctx);
                        break;

                    default:
                        //我方的metadata消息类型
                        if (Objects.equals(subType, MetadataExtendContants.utMetadataId)) {
                            List<ByteBuf> byteBufList = peer.getMetadataPieceManager().handleReceivedMetadataDataMessage(peer, data);
                            if (byteBufList != null) {
                                for (ByteBuf buf : byteBufList) {
                                    ctx.write(buf);
                                }
                                ctx.flush();
                            }
                            this.pushNewRequestPieceMessage(ctx);
                        } else if (Objects.equals(subType, MetadataExtendContants.utPex)) {
                            log.debug("收到utPex消息");
                            // 处理utPex
                            peer.onPexMessage(data);
                        } else {
                            log.debug("未知metadata消息类型: {}", subType);
                        }
                        break;
                }


            }

            default -> {
                log.debug("未知消息类型: {}", messageType);

            }
        }
    }


    private void requestPieces(ChannelHandlerContext ctx) {
        // 请求需要的分片
//        List<Integer> neededPieces = pieceManager.getNeededPieces();
//        for (Integer pieceIndex : neededPieces) {
//            if (pieceManager.canRequestMore()) {
//                sendRequest(ctx, pieceIndex, 0, 16 * 1024); // 16KB块
//            }
//        }
    }


    private void sendRequest(ChannelHandlerContext ctx, int pieceIndex, int begin, int length) {
        ByteBuf msg = ctx.alloc().buffer(17);
        msg.writeInt(13); // 长度 (1 + 12)
        msg.writeByte(6); // request消息类型

        //  payload: pieceIndex(4) + begin(4) + length(4)
        msg.writeInt(pieceIndex);
        msg.writeInt(begin);
        msg.writeInt(length);

        ctx.write(msg);
        log.debug("请求分片 " + pieceIndex + " 偏移 " + begin);
    }

    /**
     * 处理piece消息
     *
     * @param payload piece消息负载
     */
    private void handlePieceMessage(ChannelHandlerContext ctx, byte[] payload) {
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        //pieceIndex
        int pieceIndex = buffer.getInt();
        //block offset
        int offset = buffer.getInt();
        byte[] blockData = new byte[payload.length - 8];
        buffer.get(blockData);

        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        peer.onReceivedPieceBlock(pieceIndex, offset / (16 * 1024), payload.length - 8);
        peer.getPieceManager().onBlockReceived(pieceIndex, offset, blockData);


    }

    /**
     *
     * @return 是否push（flush
     */
    private boolean pushNewRequestPieceMessage(ChannelHandlerContext ctx) {
        //尝试请求
        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        List<ByteBuf> requestPieceMessages = peer.getPieceManager().getRequestPieceMessages(peer);
        if (requestPieceMessages != null) {
            this.cachedRequestDataList.addAll(requestPieceMessages);
        }
        //如果是估计是最后一次，也直接发送
        if (this.cachedRequestDataList.size() > 8 || (!this.cachedRequestDataList.isEmpty() && peer.getPieceManager().getMetadataInfo().getPieceCount() - peer.getPieceManager().getDownloadedPieces().get() <= 1)) {

            this.cachedRequestDataList.forEach(ctx::write);
            this.cachedRequestDataList.clear();
            ctx.flush();
            return true;
        }
        return false;
    }


    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("error is ", cause);
        super.exceptionCaught(ctx, cause);
    }
}
