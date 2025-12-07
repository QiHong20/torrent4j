package com.torrent4j.utils;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.model.MetadataInfo;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Slf4j
public class PeerMessage {
    /**
     * 创建metadata扩展信息握手请求
     */
    public static ByteBuf createMetadataHandshakeMessage(ChannelHandlerContext ctx) {
        // -------------------------- 1. 定义扩展握手的核心参数 --------------------------
        // 1.1 自定义 ut_metadata 子类型 ID（建议用 1/2/3，和主流客户端对齐）
        int utMetadataSubId = 3; // 适配 Transmission 常用的 3，也可动态协商
        // 1.2 客户端版本标识（可选，便于对方识别）
//        String clientVersion = "Transmission 4.0.6";
        String clientVersion = "123123";

        // -------------------------- 2. 构建 BEP-10 扩展握手的 Bencode 字典 --------------------------
        // 遵循 BEP-10 规范：{"m": {"ut_metadata": 子类型ID}, "v": 客户端版本}
        Map<String, Object> handshakeDict = new HashMap<>();
        Map<String, Integer> extMap = new HashMap<>();
        extMap.put("ut_metadata", utMetadataSubId); // 核心：声明支持 ut_metadata 扩展
//        extMap.put("ut_pex", 1); // 核心：声明支持 ut_pex 扩展




        handshakeDict.put("e", 0);
        handshakeDict.put("m", extMap);
        handshakeDict.put("p", 5000);
        //最多10个分片请求
        handshakeDict.put("reqq", 512);
        //是否纯做种
        handshakeDict.put("upload_only", 0);
        handshakeDict.put("v", clientVersion.getBytes(StandardCharsets.UTF_8));
        //TODO 端口
        handshakeDict.put("yourip", new byte[]{(byte) 192, (byte) 168,3,53});

        // 如果有metadata，则添加metadataSize
        Peer peer = PeerSessionManager.getPeer((ctx.channel()));
        MetadataInfo metaInfo =peer.getMetaInfo();
        if (metaInfo != null) {
            handshakeDict.put("metadata_size", metaInfo.getMetadataSize());
        }
//        handshakeDict.put("metadata_size",600000);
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

            log.info("Metadata 扩展握手消息发送 | ut_metadata子类型={} | Bencode={}", utMetadataSubId, new String(handshakeBody));
            return buf;
        } catch (Exception e) {
            log.error("构建 Metadata 扩展握手请求失败", e);
            buf.release(); // 异常时释放 ByteBuf，避免内存泄漏
            throw new RuntimeException("Failed to create metadata handshake request", e);
        }
    }

    /**
     * 创建 Metadata 分片请求
     */
    public static ByteBuf createMetadataPieceRequestMessage(byte utMetadata, int pieceIndex) {

        // -------------------------- 1. 构建请求的 Bencode 数据（BEP-9 规范） --------------------------
        //组装请求数据 参考资料 https://www.bittorrent.org/beps/bep_0009.html

        Map<String, Object> requestData = new HashMap<>();
        // 0 request 1 data  2 reject
        requestData.put("msg_type", 0);
        requestData.put("piece", pieceIndex);
        byte[] requestBody = Bencoding.encode(requestData);

        // -------------------------- 2. 封装 BEP-3+BEP-10 消息结构 --------------------------
        // 结构：4字节长度前缀（大端） + 1字节 Type=20（扩展消息） + 1字节 子类型ID + Bencode 负载
        int totalLength = 1 + 1 + requestBody.length; // Type(1) + 子类型(1) + 负载长度

        // 创建 Netty ByteBuf（避免内存泄漏）
        ByteBuf buf = Unpooled.buffer();
        try {
            buf.writeInt(totalLength); // 4字节大端序长度前缀（BEP-3 规则）
            buf.writeByte(20);         // Type=20（BEP-10 扩展消息固定ID）
            buf.writeByte(utMetadata); // 协商好的 ut_metadata 子类型ID（如3）
            buf.writeBytes(requestBody); // Bencode 请求体

            // 发送请求
            log.info("创建 Metadata 分片{}请求 | utMetadata={} | pieceIndex={} | Bencode={} | hex ={}", pieceIndex, utMetadata, pieceIndex, new String(requestBody),
                    ByteUtils.bytesToHexString(ByteUtils.byteBuf2Bytes(buf))

            );
            return buf;
        } catch (Exception e) {
            buf.release(); // 异常时释放 ByteBuf
            log.error("发送 Metadata 分片{}请求失败", pieceIndex, e);
            throw new RuntimeException("Failed to create  metadata piece  request", e);

        }
    }


    /**
     * 创建 interested 请求
     *
     */
    public static ByteBuf createInterestedMessage() {

        ByteBuf buf = Unpooled.buffer(5);
        try {
            buf.writeInt(1);
            buf.writeByte(2);
            return buf;
        } catch (Exception e) {
            log.error("构建 Interested 请求失败", e);
            buf.release(); // 异常时释放 ByteBuf，避免内存泄漏
            throw new RuntimeException("Failed to create Interested request", e);
        }
    }

    /**
     * 创建 haveAll 请求
     *
     */
    public static ByteBuf createHaveAllMessage() {

        ByteBuf buf = Unpooled.buffer(5);
        try {
            buf.writeInt(1);
            buf.writeByte(15);
            return buf;
        } catch (Exception e) {
            log.error("构建 haveAll 请求失败", e);
            buf.release(); // 异常时释放 ByteBuf，避免内存泄漏
            throw new RuntimeException("Failed to create haveAll request", e);
        }
    }

    /**
     * 创建 HaveNone 请求
     *
     */
    public static ByteBuf createHaveNoneMessage() {

        ByteBuf buf = Unpooled.buffer(5);
        try {
            buf.writeInt(1);
            buf.writeByte(15);
            return buf;
        } catch (Exception e) {
            log.error("构建 HaveNone 请求失败", e);
            buf.release(); // 异常时释放 ByteBuf，避免内存泄漏
            throw new RuntimeException("Failed to create HaveNone request", e);
        }
    }


    /**
     * 创建 not interested 请求
     *
     */
    public static ByteBuf createNotInterestedMessage() {

        ByteBuf buf = Unpooled.buffer(5);
        try {
            buf.writeInt(1);
            buf.writeByte(3);
            return buf;
        } catch (Exception e) {
            log.error("构建 not interested 请求失败", e);
            buf.release(); // 异常时释放 ByteBuf，避免内存泄漏
            throw new RuntimeException("Failed to create not interested request", e);
        }
    }

    /**
     * 创建 choke 请求
     *
     */
    public static ByteBuf createChokeMessage() {

        ByteBuf buf = Unpooled.buffer(5);
        try {
            buf.writeInt(1);
            buf.writeByte(0);
            return buf;
        } catch (Exception e) {
            log.error("构建 Choke请求失败", e);
            buf.release(); // 异常时释放 ByteBuf，避免内存泄漏
            throw new RuntimeException("Failed to create Choke request", e);
        }
    }

    /**
     * 创建 Unchoke 请求
     *
     */
    public static ByteBuf createUnchokeMessage() {

        ByteBuf buf = Unpooled.buffer(5);
        try {
            buf.writeInt(1);
            buf.writeByte(1);
            return buf;
        } catch (Exception e) {
            log.error("构建 Unchoke 请求失败", e);
            buf.release(); // 异常时释放 ByteBuf，避免内存泄漏
            throw new RuntimeException("Failed to create Unchoke request", e);
        }
    }


    public static ByteBuf createKeepAliveMessage() {
        return Unpooled.buffer(4).writeInt(0);

    }
}
