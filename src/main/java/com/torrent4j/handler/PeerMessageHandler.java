package com.torrent4j.handler;

import com.torrent4j.dht.model.PeerSession;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.model.Metainfo;
import com.torrent4j.utils.Bencoding;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * 消息处理 <br>
 * 参考资料 https://www.bittorrent.org/beps/bep_0003.html
 */
@Slf4j
public class PeerMessageHandler extends SimpleChannelInboundHandler<ByteBuf> {


    @Override
    public void handlerAdded(ChannelHandlerContext ctx) throws Exception {
        // 首次添加
        //发送metadata扩展信息
        if (PeerSessionManager.isSupportMetadataExtension(ctx.channel())) {
            // 发送metadata扩展信息
            ctx.writeAndFlush(this.createMetadataHandshakeRequest(ctx));
        }

        // 检查是否有metadata没有则先请求metadata数据
        if (!checkHaveMataData()) {
            if (!PeerSessionManager.isSupportMetadataExtension(ctx.channel())) {
                log.info("对方不支持metadata扩展");
                ctx.close();
            }
            //TODO 请求 metadata/在接受metadata握手后请求
        }


        super.handlerAdded(ctx);
    }

    /**
     * 创建metadata扩展信息握手请求
     *
     * @return
     */
    private ByteBuf createMetadataHandshakeRequest(ChannelHandlerContext ctx) {
        // -------------------------- 1. 定义扩展握手的核心参数 --------------------------
        // 1.1 自定义 ut_metadata 子类型 ID（建议用 1/2/3，和主流客户端对齐）
        int utMetadataSubId = 3; // 适配 Transmission 常用的 3，也可动态协商
        // 1.2 客户端版本标识（可选，便于对方识别）
        String clientVersion = "MyBTClient/0.0.1";

        // -------------------------- 2. 构建 BEP-10 扩展握手的 Bencode 字典 --------------------------
        // 遵循 BEP-10 规范：{"m": {"ut_metadata": 子类型ID}, "v": 客户端版本}
        Map<String, Object> handshakeDict = new HashMap<>();
        Map<String, Integer> extMap = new HashMap<>();
        extMap.put("ut_metadata", utMetadataSubId); // 核心：声明支持 ut_metadata 扩展
        handshakeDict.put("m", extMap);
        //最多10个分片请求
        handshakeDict.put("reqq", 10);
        //是否纯做种
        handshakeDict.put("upload_only", 0);
        handshakeDict.put("v", clientVersion);

        // 如果有metadata，则添加metadataSize
        PeerSession peerSession = PeerSessionManager.getPeerSession((ctx.channel()));
        Metainfo metaInfo = peerSession.getPeer().getMetaInfo();
        if (metaInfo != null) {
            handshakeDict.put("metadata_size", metaInfo.getMetadataSize());
        }
        byte[] handshakeBody = Bencoding.encode(handshakeDict);
        // -------------------------- 4. 封装 BEP-3 标准消息结构 --------------------------
        // BEP-3 结构：4字节长度前缀（大端） + 1字节 Type(20) + 1字节 子类型(0) + Bencode 负载
        // 计算总长度：Type(1) + 子类型(1) + Bencode 负载长度
        int totalPayloadLength = 1 + 1 + handshakeBody.length;
        ByteBuf buf = Unpooled.buffer();
        try {
            // 4.1 写入 4 字节大端序长度前缀（BEP-3 核心规则）
            buf.writeInt(totalPayloadLength);
            // 4.2 写入 1 字节扩展消息 Type（固定 20，BEP-10 规范）
            buf.writeByte(20);
            // 4.3 写入 1 字节扩展子类型（0 = 扩展握手，BEP-10 规范）
            buf.writeByte(0);
            // 4.4 写入 Bencode 编码的扩展握手负载
            buf.writeBytes(handshakeBody);

            log.info("Metadata 扩展握手请求构建完成 | ut_metadata子类型={} | Bencode={}",
                    utMetadataSubId, ByteUtils.bytesToHexString(handshakeBody));
            return buf;
        } catch (Exception e) {
            log.error("构建 Metadata 扩展握手请求失败", e);
            buf.release(); // 异常时释放 ByteBuf，避免内存泄漏
            throw new RuntimeException("Failed to create metadata handshake request", e);
        }
    }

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

            // 读取消息长度
            int length = buf.readInt();

            if (length == 0) {
                // Keep-alive消息，忽略
                continue;
            }

            if (buf.readableBytes() < length) {
                // 数据不完整，重置并等待更多数据
                buf.resetReaderIndex();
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

    private void handleMessage(ChannelHandlerContext ctx, byte messageType, byte[] payload) {
        switch (messageType) {
            case 0: // choke
                log.info("收到Choke消息");
//                pieceManager.onChoked();
                break;

            case 1: // unchoke
                log.info("收到Unchoke消息");
//                pieceManager.onUnchoked();
                requestPieces(ctx);
                break;

            case 2: // interested
                log.info("对方对我们感兴趣");
                break;

            case 3: // not interested
                log.info("对方对我们不感兴趣");
                break;

            case 4: // have
                int pieceIndex = ByteBuffer.wrap(payload).getInt();
                log.info("对方拥有分片: " + pieceIndex);
//                pieceManager.markPieceAvailable(pieceIndex);
                break;

            case 5: // bitfield
//                boolean[] bitfield = parseBitfield(payload, metainfo.getPieceCount());
//                log.info("收到Bitfield，对方拥有 " +
//                        countAvailablePieces(bitfield) + " 个分片");
//                pieceManager.updateBitfield(bitfield);
//                sendInterested(ctx); // 如果有需要的分片，表示感兴趣
                break;

            case 7: // piece
                handlePieceMessage(payload);
                break;

            case 20:
                //扩展协议 metadata
                //参考资料https://www.bittorrent.org/beps/bep_0010.html

                byte subType = payload[0];
                switch (subType) {
                    case 0:
                        byte[] data = new byte[payload.length - 1];
                        System.arraycopy(payload, 1, data, 0, data.length);
                        Object decode = Bencoding.decode(data);
                        log.info("收到Metadata消息: {}", decode);
                        break;
                    default:
                        log.info("未知消息类型: " + messageType);

                }


                break;

            default:
                log.info("未知消息类型: " + messageType);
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

    private void sendInterested(ChannelHandlerContext ctx) {
        ByteBuf msg = ctx.alloc().buffer(5);
        msg.writeInt(1);  // 长度
        msg.writeByte(2); // interested消息类型
        ctx.writeAndFlush(msg);
    }

    private void sendRequest(ChannelHandlerContext ctx, int pieceIndex, int begin, int length) {
        ByteBuf msg = ctx.alloc().buffer(17);
        msg.writeInt(13); // 长度 (1 + 12)
        msg.writeByte(6); // request消息类型

        //  payload: pieceIndex(4) + begin(4) + length(4)
        msg.writeInt(pieceIndex);
        msg.writeInt(begin);
        msg.writeInt(length);

        ctx.writeAndFlush(msg);
        log.info("请求分片 " + pieceIndex + " 偏移 " + begin);
    }

    private void handlePieceMessage(byte[] payload) {
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        int pieceIndex = buffer.getInt();
        int begin = buffer.getInt();
        byte[] blockData = new byte[payload.length - 8];
        buffer.get(blockData);

        log.info("收到分片数据: " + pieceIndex + " 偏移 " + begin +
                " 大小 " + blockData.length);

// TODO       pieceManager.onBlockReceived(pieceIndex, begin, blockData);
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
}
