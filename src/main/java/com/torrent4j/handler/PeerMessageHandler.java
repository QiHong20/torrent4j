package com.torrent4j.handler;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.PeerMessage;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;

import java.nio.ByteBuffer;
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
                log.info("对方不支持metadata扩展,关闭连接");
                ctx.close();
            }
        }


        //发送metadata扩展信息
        if (PeerSessionManager.isSupportMetadataExtension(ctx.channel())) {
            // 发送metadata扩展信息
            ctx.write(PeerMessage.createMetadataHandshakeMessage(ctx));
            metadataHandshakeCount.incrementAndGet();
        }


        if (PeerSessionManager.getPeer(ctx.channel()).getPeerExtendedSupportInfo().getSupportFastExtension()) {
            log.info("发送haveNone message");
            ctx.write(PeerMessage.createHaveNoneMessage());
        }
        log.info("发送Interested message");
        //发送Interested消息
        ctx.write(PeerMessage.createInterestedMessage());
        PeerSessionManager.getPeer(ctx.channel()).getMySessionInfo().setIsInterested(true);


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
        ctx.channel().eventLoop().scheduleAtFixedRate(() -> {
            if (!ctx.channel().isActive()) {
                return;

            }
            boolean isWrite = false;


            if ((System.currentTimeMillis() - lastLifeTime) > 60 * 1000) {
                lastLifeTime = System.currentTimeMillis();
                ctx.write(PeerMessage.createKeepAliveMessage());
                log.info("发送心跳");
                isWrite = true;
            }

            //检测是否需要获取。或者上报have
            Peer peer = PeerSessionManager.getPeer(ctx.channel());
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
        peer.getIsMetadataHandShakeDone().set(true);
        log.info("发送Interested message");
        //发送Interested消息
        ctx.write(PeerMessage.createInterestedMessage());
        peer.getMySessionInfo().setIsInterested(true);
////
////
//        log.info("发送Unchoke message");
//        //发送Interested消息
//        ctx.write(PeerMessage.createUnchokeMessage());
//        PeerSessionManager.getPeer(ctx.channel()).getMySessionInfo().setIsChoked(false);


        if (peer.getPeerExtendedSupportInfo().getSupportFastExtension()) {
            log.info("发送haveNone message");
            ctx.write(PeerMessage.createHaveNoneMessage());
        }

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
//            log.info("消息长度:{}", ByteUtils.bytesToHexString(lengthBytes));
//
//            int length= ByteUtils.bytes2Int(lengthBytes);

            // 读取消息长度
            int length = buf.readInt();

            if (length == 0) {
                // Keep-alive消息，忽略
                PeerSessionManager.getPeer(ctx.channel()).setLifeTime(System.currentTimeMillis());
                log.info("收到keep-alive消息");
                continue;
            }

            if (buf.readableBytes() < length) {
                // 数据不完整，重置并等待更多数据
                buf.resetReaderIndex();
                log.info("复位后 buf 引用计数: {}", buf.refCnt()); // 打印计数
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
        switch (messageType) {
            case 0 -> { // choke
                log.info("收到Choke消息,节点阻塞");
//                pieceManager.onChoked();
                PeerSessionManager.getPeer(ctx.channel()).getPeerSessionInfo().setIsChoked(true);
            }

            case 1 -> { // unchoke
                log.info("收到Unchoke消息, 节点非阻塞");
                PeerSessionManager.getPeer(ctx.channel()).getPeerSessionInfo().setIsChoked(false);
//                if (!this.metadataHandshakeCompleted) {
//                    ctx.write(PeerMessage.createMetadataHandshakeMessage(ctx));
//                }


                //尝试请求
                this.pushNewRequestPieceMessage(ctx);

            }

            case 2 -> { // interested
                log.info("对方对我们感兴趣");
                PeerSessionManager.getPeer(ctx.channel()).getPeerSessionInfo().setIsInterested(true);
            }
            case 3 -> { // not interested
                log.info("对方对我们不感兴趣");
                PeerSessionManager.getPeer(ctx.channel()).getPeerSessionInfo().setIsInterested(false);
            }

            case 4 -> { // have
                int pieceIndex = ByteBuffer.wrap(payload).getInt();
                log.info("对方拥有分片: {}", pieceIndex);
//                pieceManager.markPieceAvailable(pieceIndex);

                //TODO 本地没有则发送Interested消息

            }

            case 5 -> { // bitfield
                log.info("收到Bitfield消息");
//                boolean[] bitfield = parseBitfield(payload, metainfo.getPieceCount());
//                log.info("收到Bitfield，对方拥有 {} 个分片", countAvailablePieces(bitfield));
//                pieceManager.updateBitfield(bitfield);
//                sendInterested(ctx); // 如果有需要的分片，表示感兴趣
            }
            //request 6 - 请求
            case 6 -> {
                log.info("收到request消息");

            }
            // piece 7
            case 7 -> {
                log.info("收到piece7消息");
                this.handlePieceMessage(ctx, payload);
                this.pushNewRequestPieceMessage(ctx);
            }
            //cancel 8
            case 8 -> {
                log.info("收到cancel消息");

            }
            //Peers supporting the DHT set the last bit of the 8-byte reserved flags exchanged in the BitTorrent protocol handshake. Peer receiving a handshake indicating the remote peer supports the DHT should send a PORT message. It begins with byte 0x09 and has a two byte payload containing the UDP port of the DHT node in network byte order. Peers that receive this message should attempt to ping the node on the received port and IP address of the remote peer. If a response to the ping is recieved, the node should attempt to insert the new contact information into their routing table according to the usual rules.
            //https://www.bittorrent.org/beps/bep_0005.html#bittorrent-protocol-extension
            case 9 -> {

                int port = ByteUtils.bytes2Int(payload) & 0xffff;
                log.info("DhtPort  message:{}", port);
            }
            //https://www.bittorrent.org/beps/bep_0006.html
            case 14 -> {
                PeerSessionManager.getPeer(ctx.channel()).getFastExtendedInfo().setHaveAll(true);
                log.info("收到Have All消息");
            }
            //https://www.bittorrent.org/beps/bep_0006.html
            //have none
            case 15 -> {
                PeerSessionManager.getPeer(ctx.channel()).getFastExtendedInfo().setHaveNone(true);
                log.info("收到Have None消息");
            }
            case 16 -> {
                //https://www.bittorrent.org/beps/bep_0004.html
                log.info("收到拒绝请求");
            }

            case 17 -> {
                //Allowed Fast
                //https://www.bittorrent.org/beps/bep_0006.html
                //https://www.bittorrent.org/beps/bep_0004.html
                log.info("收到允许快速");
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
                                ctx.write(PeerMessage.createMetadataHandshakeMessage(ctx));
                            }
                        }
                        this.checkAndSetStatus(ctx);
                        break;

                    default:
                        Peer peer = PeerSessionManager.getPeer(ctx.channel());
                        //我方的metadata消息类型
                        if (Objects.equals(subType, 3)) {
                            List<ByteBuf> byteBufList = peer.getMetadataPieceManager().handleReceivedMetadataDataMessage(peer, data);
                            if (byteBufList != null) {
                                for (ByteBuf buf : byteBufList) {
                                    ctx.write(buf);
                                }
                                ctx.flush();
                            }
                            this.pushNewRequestPieceMessage(ctx);
                        } /*else if (Objects.equals(subType, peer.getMetadataExtendInfo().getUtPex())) {
                            log.info("收到utPex消息");
                            //处理utPex
                        } */ else {
                            log.info("未知metadata消息类型: {}", subType);
                        }
                        break;
                }


            }

            default -> {
                log.info("未知消息类型: {}", messageType);

            }
        }
    }

    /**
     * 计算bitfield中可用的分片数量
     *
     * @param bitfield 分片可用性数组，true表示可用
     * @return 可用分片数量
     */
    private int countAvailablePieces(boolean[] bitfield) {
        if (bitfield == null) return 0;

        int count = 0;
        for (boolean available : bitfield) {
            if (available) count++;
        }
        return count;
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
        log.info("请求分片 " + pieceIndex + " 偏移 " + begin);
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
        peer.onCompleteRequestPieceBlock(pieceIndex, offset / (16 * 1024));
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
        if (this.cachedRequestDataList.size() > 8 || (!this.cachedRequestDataList.isEmpty()&&peer.getPieceManager().getMetadataInfo().getPieceCount() - peer.getPieceManager().getDownloadedPieces().get() <= 1)) {

            this.cachedRequestDataList.forEach(ctx::write);
            this.cachedRequestDataList.clear();
            ctx.flush();
            return true;
        }
        return false;
    }

    private boolean[] parseBitfield(byte[] bitfield, int totalPieces) {
        boolean[] pieces = new boolean[totalPieces];
        for (int i = 0; i < totalPieces; i++) {
            int byteIndex = i / 8;
            int bitIndex = 7 - (i % 8);
            if (byteIndex < bitfield.length) {
                pieces[i] = ((bitfield[byteIndex] >> bitIndex) & 1) == 1;
            }
        }
        return pieces;
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("error is ", cause);
        super.exceptionCaught(ctx, cause);
    }
}
