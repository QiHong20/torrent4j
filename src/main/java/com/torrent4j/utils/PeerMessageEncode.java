package com.torrent4j.utils;

import com.torrent4j.contants.MetadataExtendContants;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.model.MetadataInfo;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Slf4j
public class PeerMessageEncode {
    /**
     * 创建metadata扩展信息握手请求
     */
    public static ByteBuf createMetadataHandshakeMessage(Peer peer) {
        // -------------------------- 1. 定义扩展握手的核心参数 --------------------------
        // 1.1 自定义 ut_metadata 子类型 ID（建议用 1/2/3，和主流客户端对齐）
        // 1.2 客户端版本标识（可选，便于对方识别）
//        String clientVersion = "jTorrent 0.0.1";
        String clientVersion = "Transmission 4.0.6";


        // -------------------------- 2. 构建 BEP-10 扩展握手的 Bencode 字典 --------------------------
        // 遵循 BEP-10 规范：{"m": {"ut_metadata": 子类型ID}, "v": 客户端版本}
        Map<String, Object> handshakeDict = new HashMap<>();
        Map<String, Integer> extMap = new HashMap<>();
        extMap.put("ut_metadata", MetadataExtendContants.utMetadataId); // 核心：声明支持 ut_metadata 扩展
        extMap.put("ut_pex", MetadataExtendContants.utPex); // 核心：声明支持 ut_pex 扩展

        handshakeDict.put("e", 0);
        handshakeDict.put("m", extMap);
        handshakeDict.put("p", 5000);
        //最多10个分片请求
        handshakeDict.put("reqq", 512);
        //是否纯做种
        handshakeDict.put("upload_only", 0);
        handshakeDict.put("v", clientVersion.getBytes(StandardCharsets.UTF_8));
        handshakeDict.put("yourip", NetUtils.parseIpToBytes(peer.getIp()));

        // 如果有metadata，则添加metadataSize
        MetadataInfo metaInfo = peer.getMetadataInfo();
        if (metaInfo != null) {
            handshakeDict.put("metadata_size", metaInfo.getMetadataSize());
        }
        byte[] handshakeBody = BEncodeParser.encode(handshakeDict);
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

            log.info("Metadata 扩展握手消息发送 | ut_metadata子类型={} | Bencode={}", MetadataExtendContants.utMetadataId, new String(handshakeBody));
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
    public static ByteBuf createMetadataPieceRequestMessage(int utMetadata, int pieceIndex) {

        // -------------------------- 1. 构建请求的 Bencode 数据（BEP-9 规范） --------------------------
        //组装请求数据 参考资料 https://www.bittorrent.org/beps/bep_0009.html

        Map<String, Object> requestData = new HashMap<>();
        // 0 request 1 data  2 reject
        requestData.put("msg_type", 0);
        requestData.put("piece", pieceIndex);
        byte[] requestBody = BEncodeParser.encode(requestData);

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
                    ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(buf))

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
            buf.writeByte(14);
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
     * 创建 Bitfield 消息（BT 协议标准格式）
     *
     * @return 符合 BT 协议的 Bitfield 消息 ByteBuf
     */
    public static ByteBuf createBitfieldMessage(PieceManager pieceManager) {
        // 1. 核心参数计算
        int totalPieceCount = pieceManager.getMetadataInfo().getPieceCount(); // 总 Piece 数（BitSet 的大小）
        int bitfieldByteLen = (totalPieceCount + 7) / 8; // 位图字节数（向上取整）
        int messageBodyLen = 1 + bitfieldByteLen; // 消息体长度 = 类型字节(1) + 位图字节数
        int totalMsgLen = 4 + messageBodyLen; // 总消息长度 = 长度前缀(4) + 消息体长度

        // 2. 初始化 ByteBuf（池化内存，减少GC）
        ByteBuf bitfieldBuf = Unpooled.buffer(totalMsgLen);

        // 3. 写入长度前缀（4字节，大端序，BT协议硬性要求）
        bitfieldBuf.writeInt(messageBodyLen);

        // 4. 写入消息类型（1字节，Bitfield固定为5）
        bitfieldBuf.writeByte(5);

        // 5. 写入位图数据（核心：位序转换，bit7对应小索引Piece）
        byte[] bitfieldBytes = new byte[bitfieldByteLen];
        for (int pieceIndex = 0; pieceIndex < totalPieceCount; pieceIndex++) {
            // 仅处理已完成的 Piece
            if (pieceManager.getHavePieces().get(pieceIndex)) {
                int byteIdx = pieceIndex / 8; // 定位到对应的字节
                int bitIdx = 7 - (pieceIndex % 8); // 关键：bit7对应小索引，bit0对应大索引
                bitfieldBytes[byteIdx] |= (byte) (1 << bitIdx); // 将该位设为1
            }
        }
        bitfieldBuf.writeBytes(bitfieldBytes);

        return bitfieldBuf;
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

    public static ByteBuf createHaveMessage(Integer pieceIndex) {


        ByteBuf haveMsg = Unpooled.buffer(9);
        try {
            // 3. 写入协议头：4字节长度前缀（固定为5，因为 1字节类型 + 4字节索引 = 5）
            haveMsg.writeInt(5); // 大端序（Netty 默认大端，符合BT协议）

            // 4. 写入消息类型：Have 消息类型码为 4
            haveMsg.writeByte(4);

            // 5. 写入 Piece 索引（大端序，BT协议强制要求）
            haveMsg.writeInt(pieceIndex);
            return haveMsg;
        } catch (Exception e) {
            // 异常时释放缓冲区，避免内存泄漏
            haveMsg.release();
            throw new RuntimeException("构建 Have 消息失败, Piece索引: " + pieceIndex, e);
        }
    }

    public static ByteBuf createKeepAliveMessage() {
        return Unpooled.buffer(4).writeInt(0);

    }

    public static ByteBuf createPieceMessage(int pieceIndex, int blockOffset, byte[] blockData) {
        return Unpooled.buffer(4 + 1 + 4 + 4 + blockData.length)
                .writeInt(blockData.length + 9)
                .writeByte(7)
                .writeInt(pieceIndex)
                .writeInt(blockOffset)
                .writeBytes(blockData);
    }

    /**
     * 构建 BT Type=6（Request）请求 Piece Block 的消息
     * 严格遵循 BEP-0003 规范：https://www.bittorrent.org/beps/bep_0003.html
     *
     * @param pieceIndex  请求的 Piece 索引（从 0 开始）
     * @param blockIndex  请求的 Block 在 Piece 内的索引（从 0 开始）
     * @param totalLength 整个文件的总长度（字节），用于计算最后一个 Piece 的实际大小
     * @param pieceLength Metadata 中定义的单个 Piece 长度（字节，通常为 16KB 整数倍）
     * @return 符合 BT 协议的 Request 消息 ByteBuf（大端序，池化缓冲区）
     * @throws IllegalArgumentException 非法参数时抛出
     */
    public static ByteBuf createRequestPieceMessage(int pieceIndex, int blockIndex, long totalLength, int pieceLength) {
        // ========== 1. 前置参数校验 ==========
        // 基础边界校验
        if (pieceIndex < 0) {
            throw new IllegalArgumentException("Piece 索引不能为负数: " + pieceIndex);
        }
        if (blockIndex < 0) {
            throw new IllegalArgumentException("Block 索引不能为空且不能为负数: " + blockIndex);
        }
        if (pieceLength <= 0) {
            throw new IllegalArgumentException("Piece 长度必须大于 0: " + pieceLength);
        }
        if (totalLength < 0) {
            throw new IllegalArgumentException("文件总长度不能为负数: " + totalLength);
        }

        // 校验 Piece 索引是否超出范围
        long totalPieces = (totalLength + pieceLength - 1) / pieceLength; // 总 Piece 数（向上取整）
        if (pieceIndex >= totalPieces) {
            throw new IllegalArgumentException(
                    String.format("Piece 索引超出范围: 当前索引=%d, 总 Piece 数=%d", pieceIndex, totalPieces)
            );
        }

        // ========== 2. 计算 Block 核心参数 ==========
        final int DEFAULT_BLOCK_SIZE = 16 * 1024; // BT 协议默认 Block 大小 16KB
        // 计算当前 Piece 的实际长度（最后一个 Piece 可能小于定义的 pieceLength）
        long currentPieceActualLength = calculatePieceActualLength(pieceIndex, pieceLength, totalLength);
        // 计算 Block 在 Piece 内的字节偏移（begin）
        int blockBeginOffset = blockIndex * DEFAULT_BLOCK_SIZE;
        // 计算当前 Block 的长度（最后一个 Block 可能小于 16KB）
        int blockLength = calculateBlockLength(blockBeginOffset, DEFAULT_BLOCK_SIZE, currentPieceActualLength);

        // 校验 Block 索引是否超出当前 Piece 的 Block 总数
        int maxBlockIndex = (int) ((currentPieceActualLength + DEFAULT_BLOCK_SIZE - 1) / DEFAULT_BLOCK_SIZE) - 1;
        if (blockIndex > maxBlockIndex) {
            throw new IllegalArgumentException(
                    String.format("Block 索引超出当前 Piece 范围: Piece=%d, Block索引=%d, 最大Block索引=%d",
                            pieceIndex, blockIndex, maxBlockIndex)
            );
        }

        // ========== 3. 构建 Request 消息（严格遵循 BEP-0003 规范） ==========
        // Request 消息总长度：4字节长度前缀 + 1字节ID + 4字节index + 4字节begin + 4字节length = 17字节
        ByteBuf requestBuf = Unpooled.buffer(17);

        // 3.1 写入长度前缀（固定为 13，即 ID+负载的总长度：1+4+4+4=13）
        requestBuf.writeInt(13);
        // 3.2 写入消息 ID（固定为 6，Type=6）
        requestBuf.writeByte(6);
        // 3.3 写入 Piece 索引（大端序）
        requestBuf.writeInt(pieceIndex);
        // 3.4 写入 Block 偏移（begin，大端序）
        requestBuf.writeInt(blockBeginOffset);
        // 3.5 写入 Block 长度（大端序）
        requestBuf.writeInt(blockLength);

        return requestBuf;
    }

    public static ByteBuf createMetadataPieceMessage(Peer peer, Integer pieceIndex, byte[] pieceData) {

        Map<String, Object> map = new HashMap<>();
        map.put("msg_type", 1);
        map.put("piece", pieceIndex);
        map.put("total_size", peer.getMetadataInfo().getMetadataSize());

        byte[] encode = BEncodeParser.encode(map);


        return Unpooled.buffer(4 + 1 + 1 + pieceData.length + encode.length)
                .writeInt(pieceData.length + 2 + encode.length)
                .writeByte(20)
                .writeByte(peer.getMetadataExtendInfo().getUtMetadata())
                .writeBytes(encode)
                .writeBytes(pieceData);
    }

    /**
     * 构建 BEP-0009 规范的 Metadata Reject 消息
     * 用途：拒绝对方的 Metadata 分片请求（无该分片、未获取完整 Metadata、触发限流等）
     * 协议参考：https://www.bittorrent.org/beps/bep_0009.html
     *
     * @param peer       发送方 Peer（持有协商的 ut_metadata 扩展ID）
     * @param pieceIndex 被拒绝的分片索引（必须与对方请求的索引一致）
     * @return 完整的 BitTorrent 扩展消息 ByteBuf（Netty 发送后自动释放，或调用方手动释放）
     * @throws IllegalArgumentException 非法参数（Peer为空、分片索引为负等）
     */
    public static ByteBuf createMetadataRejectMessage(Peer peer, Integer pieceIndex) {
        // 1. 参数校验（避免非法数据）
        if (peer == null || peer.getMetadataExtendInfo() == null) {
            throw new IllegalArgumentException("Peer or its metadata extend info cannot be null");
        }
        if (pieceIndex == null || pieceIndex < 0) {
            throw new IllegalArgumentException("Rejected piece index must be non-negative");
        }

        // 2. 构建 BEncode 字典（BEP-0009 规定 reject 消息的结构）
        Map<String, Object> map = new HashMap<>();
        map.put("msg_type", 2); // reject 消息固定 msg_type=2（BEP-0009 规范）
        map.put("piece", pieceIndex); // 必须返回对方请求的分片索引，让对方对应

        // 3. BEncode 序列化（复用你的 BEncodeParser，确保标准实现）
        byte[] encode = BEncodeParser.encode(map);

        // 4. 计算长度（和 data 消息逻辑一致，只是无分片数据）
        int extendIdLength = 1; // ut_metadata 扩展ID（1字节）
        int bencodedDictLength = encode.length;
        // 消息长度字段的值 = 扩展ID(1) + BEncode字典长度（无分片数据）
        int messageBodyLength = extendIdLength + bencodedDictLength;
        // 缓冲区总大小 = 4(长度字段) + 1(扩展标识) + 1(扩展ID) + BEncode字典长度
        int bufferSize = 4 + 1 + extendIdLength + bencodedDictLength;

        // 5. 构建完整消息
        ByteBuf message = Unpooled.buffer(bufferSize);
        try {
            message.writeInt(messageBodyLength); // 4字节大端长度（后续所有字节总长度）
            message.writeByte(20); // 扩展协议标识（BEP-0010 固定为20）
            message.writeByte(peer.getMetadataExtendInfo().getUtMetadata()); // 协商的扩展ID
            message.writeBytes(encode); // BEncode 字典（无分片数据，这是 reject 和 data 的核心区别）

            return message;
        } catch (Exception e) {
            message.release();
            throw new RuntimeException("Failed to create metadata reject message for piece " + pieceIndex, e);
        }
    }

    /**
     * 计算单个 Piece 的实际长度（处理最后一个 Piece 小于定义长度的情况）
     */
    public static int calculatePieceActualLength(int pieceIndex, int pieceLength, long totalLength) {
        long totalPieces = (totalLength + pieceLength - 1) / pieceLength;
        // 最后一个 Piece：总长度 - 前面所有 Piece 的总长度
        if (pieceIndex == totalPieces - 1) {
            return Math.toIntExact(totalLength - (long) pieceIndex * pieceLength);
        }
        // 非最后一个 Piece：使用定义的 Piece 长度
        return pieceLength;
    }

    /**
     * 计算单个 Block 的长度（最后一个 Block 可能小于 16KB）
     */
    public static int calculateBlockLength(int blockBeginOffset, int defaultBlockSize, long pieceActualLength) {
        // 剩余未请求的字节数
        long remainingBytes = pieceActualLength - blockBeginOffset;
        // 剩余字节 < 默认 Block 大小 → 取剩余字节数，否则取默认大小
        return remainingBytes < defaultBlockSize ? (int) remainingBytes : defaultBlockSize;
    }

    /**
     * 创建握手消息
     */
    public static ByteBuf createHandshakeMessage(byte[] fileNodeId, byte[] peerId) {
        ByteBuf buf = Unpooled.buffer(68);

        // 协议长度 (1字节)
        buf.writeByte(0x13);

        // 协议字符串 (19字节)
        buf.writeBytes("BitTorrent protocol".getBytes(StandardCharsets.US_ASCII));

        // 保留字节

        ByteBuf extensionData = createExtensionData();
        buf.writeBytes(extensionData);
        extensionData.release();

        // Info hash (20字节)
//        buf.writeBytes(peer.getFileNodeId());
        buf.writeBytes(fileNodeId);

        // Peer ID (20字节) (nodeId
//        buf.writeBytes(peer.getTask().getTaskManager().getDhtManager().getNodeId());
        buf.writeBytes(peerId);
        log.info("发送握手消息: {}", ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(buf)));
        return buf;

    }

    /**
     * 创建扩展数据
     */
    private static ByteBuf createExtensionData() {

        ByteBuf buf = Unpooled.buffer(8);
        byte[] reserved = new byte[8];

        // 第5个字节（索引5）：设置第4位为1（0x10）表示支持扩展协议（BEP 10）
        //参考资料 https://www.bittorrent.org/beps/bep_0010.html
        // 这是Metadata交换的基础
        reserved[5] |= 0x10;  // 二进制：00010000

        // 第7个字节（索引7）：设置第0位为1（0x01）表示支持DHT（BEP 5）
        // 参考资料 https://www.bittorrent.org/beps/bep_0005.html
        reserved[7] |= 0x01;  // 二进制：00000001
        // Fast Extension（快速扩展）的主要目的是优化新加入的下载者（Peer）的下载启动速度，解决传统协议中“最初几分钟下载缓慢”的问题。
        // 参考资料 https://www.bittorrent.org/beps/bep_0006.html
        reserved[7] |= 0x04;  // 二进制：00010000

//TODO        reserved[5] |= 0x08;



        // 将字节数组写入ByteBuf
        buf.writeBytes(reserved);


        return buf;
    }

}
