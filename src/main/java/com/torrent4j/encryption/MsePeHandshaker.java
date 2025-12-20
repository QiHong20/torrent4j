package com.torrent4j.encryption;

import com.torrent4j.kad.NodeId;
import com.torrent4j.utils.BigIntegers;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.PeerMessageEncode;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.binary.Hex;

import java.math.BigInteger;
import java.util.concurrent.TimeUnit;

/**
 * MSE/PE 加密握手核心逻辑（支持 Client 主动发起、Server 被动响应）<br>
 * <a href="https://jwodder.github.io/kbits/posts/bt-encrypt/">参考资料</a>
 */
@Slf4j
public class MsePeHandshaker {
    // 角色（主动发起方/被动接收方）
    public enum Role {CLIENT, SERVER}

    private final Role role;
    private final byte[] skey; // 共享密钥（种子 infoHash，20 字节）
    private final ChannelHandlerContext ctx; // Netty 通道上下文
    private final MsePeHandshakeCallback callback; // 握手结果回调

    /**
     * 私钥
     */
    private BigInteger Xa;
    /**
     * 公钥
     */
    private byte[] Ya;
    /**
     * 共享密钥
     */
    private BigInteger S;
    /**
     * 共享密钥 字节数组
     */
    private byte[] SBytes;
    /**
     * 出站加密器
     */
    private Rc4Cipher outboundCipher;
    /**
     * 入站解密器
     */
    private Rc4Cipher inboundCipher;

    // 握手状态
    private volatile HandshakeState state = HandshakeState.INIT;
    private int selectedCryptoMode; // 协商后的加密模式

    // 握手状态枚举
    private enum HandshakeState {
        INIT, // 初始化
        PUBLIC_KEY_EXCHANGED, // 公钥交换完成
        HANDSHAKE_COMPLETED, // 握手成功
        HANDSHAKE_FAILED // 握手失败
    }

    /**
     * 构造函数
     *
     * @param role     角色（CLIENT/SERVER）
     * @param skey     种子 infoHash（20 字节）
     * @param ctx      Netty 通道上下文
     * @param callback 握手结果回调
     */
    public MsePeHandshaker(Role role, byte[] skey, ChannelHandlerContext ctx, MsePeHandshakeCallback callback) {
        this.role = role;
        this.skey = skey;
        this.ctx = ctx;
        this.callback = callback;

        // 校验 infoHash 长度（必须 20 字节）
        if (skey == null || skey.length != 20) {
            throw new IllegalArgumentException("SKEY (infoHash) must be 20 bytes");
        }

        // 启动握手超时定时器（30 秒）
        ctx.channel().eventLoop().schedule(() -> {
            if (state != HandshakeState.HANDSHAKE_COMPLETED) {
                fail("Handshake timeout");
            }
        }, MsePeConstants.HANDSHAKE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
    }

    /**
     * 启动握手（Client 主动发起时调用）
     */
    public void startHandshake() {
        if (role != Role.CLIENT) {
            throw new IllegalStateException("Only CLIENT can start handshake actively");
        }
        //The client generates a random integer Xa to use as its private key for this connection only. Xa must be at least 128 bits long; using more than 180 bits is not believed to add further security. 160 bits is recommended.
        //=============================== 1. 生成私钥 (随机160位私钥)
        this.Xa = MsePeConstants.generatePrivateKey();
        //The client calculates its public key: Ya = pow(G, Xa) mod P.
        //===================================计算公钥(Ya = pow(G, Xa) mod P
        this.Ya = MsePeConstants.generatePublicKey(Xa);
        //The client sends packet 1: Ya encoded as a 96-byte (768-bit) big-endian integer, followed by a string of random bytes with a randomly-chosen length from 0 to 512.
        //=========================== 2. 发送 Packet 1（公钥 + 随机填充）
        byte[] pad = MsePeConstants.generatePadData();
        ByteBuf packet1 = this.buildPublicKeyPacket(Ya, pad);
        log.info("发送cilent packet1 消息}");
        ctx.writeAndFlush(packet1);
        // 3. 更新状态
        state = HandshakeState.PUBLIC_KEY_EXCHANGED;
    }

    /**
     * 处理接收到的握手数据（Netty 通道读取数据时调用）
     */
    public void handleReceivedData(ByteBuf data) {
        if (state == HandshakeState.HANDSHAKE_COMPLETED || state == HandshakeState.HANDSHAKE_FAILED) {
            return;
        }

        try {
            switch (state) {
                case INIT:
                    // Server 初始状态：接收 Packet 1（Client 公钥）
                    if (role == Role.SERVER) {
                        handleServerReceivePublicKey(data);
                    }
                    break;
                case PUBLIC_KEY_EXCHANGED:
                    // 公钥交换完成后，处理后续 Packet（3/4）
                    if (role == Role.CLIENT) {
                        // Client 状态：需区分接收的是 Packet 2（公钥）还是 Packet 4（响应）
                        if (inboundCipher == null) {
                            // 未初始化加密器 → 收到的是 Packet 2（Server 公钥）
                            log.debug("接收到packet2 消息：数据长度:{}", data.readableBytes());
                            this.handleClientReceivePublicKey(data);
                        } else {
                            // 已初始化加密器 → 收到的是 Packet 4（Server 响应）
                            log.debug("Client received Packet 4 (state=PUBLIC_KEY_EXCHANGED, cipher initialized), start handling");
                            this.handleClientReceivePacket4(data);
                        }
                    } else {
                        handleServerReceivePacket3(data);
                    }
                    break;
                default:
                    break;
            }
        } catch (Exception e) {
            log.error("error is ", e);
            fail("Handle received data failed: " + e.getMessage());
        }
    }

    /**
     * Server 处理 Client 发送的 Packet 1（公钥交换）
     */
    private void handleServerReceivePublicKey(ByteBuf data) {
        // 1. 校验 Packet 1 长度（96~608 字节）
        int dataLen = data.readableBytes();
        if (dataLen < 96 || dataLen > 96 + MsePeConstants.MAX_PAD_LENGTH) {
            fail("Invalid Packet 1 length: " + dataLen);
            return;
        }
        // 2. 提取 Client 公钥（前 96 字节）
        byte[] clientPublicKey = new byte[96];
        data.readBytes(clientPublicKey);
        // 3. 生成 Server 私钥和公钥
        this.Xa = MsePeConstants.generatePrivateKey();
        this.Ya = MsePeConstants.generatePublicKey(Xa);
        // 4. 计算共享密钥 S
        this.S = MsePeConstants.calculateSharedSecret(Xa, clientPublicKey);
//        this.sharedSecretBytes = MsePeConstants.toFixedLengthBytes(S, 96);
        this.SBytes = BigIntegers.encodeUnsigned(S, 96);
        // 5. 发送 Packet 2（Server 公钥 + 随机填充）
        byte[] pad = MsePeConstants.generatePadData();
        ByteBuf packet2 = buildPublicKeyPacket(Ya, pad);
        ctx.writeAndFlush(packet2);
        // 6. 更新状态
        state = HandshakeState.PUBLIC_KEY_EXCHANGED;
    }

    /**
     * Server 处理 Client 发送的 Packet 3（加密协商与验证）
     */
    private void handleServerReceivePacket3(ByteBuf data) {
        // 1. 提取验证段（前 40 字节）
        if (data.readableBytes() < 40) {
            fail("Packet 3 too short (missing verify segment)");
            return;
        }
        byte[] req1Hash = new byte[20];
        data.readBytes(req1Hash);
        byte[] req2XorReq3 = new byte[20];
        data.readBytes(req2XorReq3);

        // 2. 验证 req1 哈希（HASH("req1" + S)）
        byte[] expectedReq1Hash = MsePeConstants.sha1(MsePeConstants.REQ1, SBytes);
        if (!java.util.Arrays.equals(req1Hash, expectedReq1Hash)) {
            fail("req1 hash verify failed");
            return;
        }

        // 3. 验证 SKEY（infoHash 一致性）
        byte[] req3Hash = MsePeConstants.sha1(MsePeConstants.REQ3, SBytes);
        byte[] expectedReq2Hash = xor(req2XorReq3, req3Hash);
        byte[] actualReq2Hash = MsePeConstants.sha1(MsePeConstants.REQ2, skey);
        if (!java.util.Arrays.equals(expectedReq2Hash, actualReq2Hash)) {
            fail("SKEY (infoHash) verify failed");
            return;
        }

        // 4. 初始化 RC4 加密器（Server 与 Client 反向）
        byte[] inboundKey = MsePeConstants.deriveRc4Key(true, SBytes, skey); // 接收 Client 数据的密钥
        byte[] outboundKey = MsePeConstants.deriveRc4Key(false, SBytes, skey); // 发送给 Client 数据的密钥
        this.inboundCipher = new Rc4Cipher(inboundKey);
        this.outboundCipher = new Rc4Cipher(outboundKey);

        // 5. 解密 Packet 3 加密段
        byte[] encryptedData = new byte[data.readableBytes()];
        data.readBytes(encryptedData);
        byte[] decryptedData = inboundCipher.encrypt(encryptedData);
        ByteBuf decryptedBuf = io.netty.buffer.Unpooled.wrappedBuffer(decryptedData);

        // 6. 验证 VC（8 字节全 0）
        byte[] vc = new byte[8];
        decryptedBuf.readBytes(vc);
        if (!java.util.Arrays.equals(vc, MsePeConstants.VC)) {
            fail("VC verify failed");
            return;
        }

        // 7. 解析 crypto_provide（Client 支持的加密模式）
        int cryptoProvide = decryptedBuf.readInt();
        if ((cryptoProvide & MsePeConstants.CRYPTO_RC4) != 0) {
            selectedCryptoMode = MsePeConstants.CRYPTO_RC4; // 优先选择 RC4 模式
        } else if ((cryptoProvide & MsePeConstants.CRYPTO_PLAINTEXT) != 0) {
            selectedCryptoMode = MsePeConstants.CRYPTO_PLAINTEXT; // 降级为明文模式
        } else {
            fail("No supported crypto mode");
            return;
        }

        // 8. 处理 PadC（仅同步密钥流，丢弃内容）
        int padCLength = decryptedBuf.readShort();
        if (padCLength > 0) {
            decryptedBuf.skipBytes(padCLength);
        }

        // 9. 解析初始数据 IA（BT 握手消息）
        int iaLength = decryptedBuf.readShort();
        byte[] ia = new byte[iaLength];
        decryptedBuf.readBytes(ia);

        // 10. 发送 Packet 4（Server 响应）
        sendServerPacket4();

        // 11. 握手完成，回调结果
        state = HandshakeState.HANDSHAKE_COMPLETED;
        callback.onSuccess(selectedCryptoMode, outboundCipher, inboundCipher, ia);
    }

    /**
     * Client 处理 Server 发送的 Packet 2（公钥交换响应）
     * 对应协议步骤：
     * 1. The client extracts Yb from the first 96 bytes of packet 2
     * 2. computes the Diffie-Hellman shared secret: S = pow(Yb, Xa) mod P
     * 3. Xa is then securely discarded
     * 4. S is encoded as a 96-byte (768-bit) big-endian integer
     * 5. 触发发送 Packet 3（后续加密协商）
     */
    private void handleClientReceivePublicKey(ByteBuf data) {
        // 1. 校验数据可读性（避免空数据）
        if (!data.isReadable()) {
            log.error("Client received empty Packet 2");
            fail("Empty Packet 2 received");
            return;
        }

        int dataLen = data.readableBytes();
        log.debug("Client 处理 Packet 2 ( length: {})", dataLen);

        // 2. 校验 Packet 2 长度（协议要求：96 字节公钥 + 0~512 字节填充 → 总长度 96~608）
        if (dataLen < 96 || dataLen > 96 + MsePeConstants.MAX_PAD_LENGTH) {
            log.error("Invalid Packet 2 length: {} (must be 96~608)", dataLen);
            fail("Invalid Packet 2 length: " + dataLen);
            return;
        }

        try {
            // 3. 提取 Server 公钥 Yb（前 96 字节）→ 协议步骤：extracts Yb from the first 96 bytes of packet 2
            byte[] serverPublicKey = new byte[96];
            data.readBytes(serverPublicKey);

            // 4. 校验私钥是否存在（理论上 Client 发送 Packet 1 时已生成，双重防护）
            if (this.Xa == null) {
                log.error("Client private key Xa is null when handling Packet 2");
                fail("Private key not initialized");
                return;
            }
            log.info("计算共享密钥");
            // 5. 计算 Diffie-Hellman 共享密钥 S → 协议步骤：computes S = pow(Yb, Xa) mod P
            this.S = MsePeConstants.calculateSharedSecret(Xa, serverPublicKey);
            log.debug("Computed Diffie-Hellman shared secret S");

            // 6. 安全丢弃私钥 Xa → 协议步骤：Xa is then securely discarded（置为 null 让 GC 回收，避免内存残留）
            this.Xa = null;
            log.debug("Client private key Xa discarded securely");

            // 7. S 编码为 96 字节大端整数 → 协议步骤：S is encoded as a 96-byte big-endian integer
            //客户端从数据包2的前96个字节中提取Yb，并计算迪菲-赫尔曼共享密钥：S = pow(Yb, Xa) mod P。然后，Xa被安全丢弃。
//            this.sharedSecretBytes = MsePeConstants.toFixedLengthBytes(S, 96);
            this.SBytes = BigIntegers.encodeUnsigned(S, 96);
            log.debug("Shared secret S encoded to 96-byte big-endian bytes");

            // 8. 读取并丢弃 Packet 2 中的填充数据（仅同步通道，无实际意义）
            int padLength = dataLen - 96;
            if (padLength > 0) {
//                String s = ByteUtils.bytes2HexString(ByteUtils.byteBuf2Bytes(data));
//                log.debug("Packet 2 pad data: {}", s);
                data.skipBytes(padLength);
                log.debug("Discarded Packet 2 pad data (length: {})", padLength);
            }

            // 9. 发送 Packet 3（触发加密器初始化 + 加密协商）
            this.sendClientPacket3();
            log.debug("Client sent Packet 3 (encryption negotiation) after handling Packet 2");

        } catch (Exception e) {
            log.error("Failed to process Packet 2", e);
            fail("Process Packet 2 failed: " + e.getMessage());
        }
    }

    /**
     * Client 发送 Packet 3（加密协商与验证包）
     * 对应协议步骤：
     * Packet 3 结构 = 验证段（40 字节明文） + 加密段（RC4 加密）
     * 验证段：HASH("req1" + S) + (HASH("req2" + SKEY) XOR HASH("req3" + S))
     * 加密段：RC4(VC + crypto_provide + len(PadC) + PadC + len(IA) + IA)
     */
    private void sendClientPacket3() {
        // 前置校验：确保共享密钥已初始化（双重防护）
        if (this.SBytes == null || this.SBytes.length != 96) {
            log.error("Shared secret S is not initialized or invalid (must be 96 bytes)");
            fail("Invalid shared secret S");
            return;
        }
        if (this.skey == null || this.skey.length != 20) {
            log.error("SKEY (infoHash) is invalid (must be 20 bytes)");
            fail("Invalid SKEY (infoHash)");
            return;
        }

        try {
            // ==================== 1. 构建验证段（40 字节明文，Server 用于验证 S 和 SKEY）====================
            log.debug("Building Packet 3 verify segment (40 bytes plaintext)");

            // 1.1 前 20 字节：HASH("req1" + S) → 用于 Server 验证共享密钥 S 一致性
            log.info("执行 HASH(\"req1\" + S)");
            byte[] req1Hash = MsePeConstants.sha1(MsePeConstants.REQ1, this.SBytes);
            log.debug("生成 req1Hash (HASH(\"req1\" + S)): {}", Hex.encodeHexString(req1Hash));

            // 1.2 后 20 字节：HASH("req2" + SKEY) XOR HASH("req3" + S) → 用于 Server 验证 SKEY（infoHash）
            log.info("执行(HASH(\"req2\" + SKEY)");
            byte[] req2Hash = MsePeConstants.sha1(MsePeConstants.REQ2, this.skey); // SKEY = infoHash（20 字节）
            log.debug("生成 req2Hash  {}", Hex.encodeHexString(req2Hash));
            log.info("执行HASH(\"req3\" + S))");
            byte[] req3Hash = MsePeConstants.sha1(MsePeConstants.REQ3, this.SBytes);
            log.debug("生成 req3Hash  {}", Hex.encodeHexString(req3Hash));
            byte[] req2XorReq3 = xor(req2Hash, req3Hash); // 异或运算
            log.debug("生成 req2Hash XOR req3Hash: {}", Hex.encodeHexString(req2XorReq3));

            // 验证段组装（40 字节 = req1Hash + req2XorReq3）
            ByteBuf verifySegment = Unpooled.buffer(40);
            verifySegment.writeBytes(req1Hash);
            verifySegment.writeBytes(req2XorReq3);

            // ==================== 2. 构建加密段明文（未加密前的原始内容）====================
            log.debug("构建加密段明文（未加密前的原始内容");

            ByteBuf encryptPlainSegment = Unpooled.buffer();
            // 2.1 VC：8 字节全 0 → 用于 Server 验证 RC4 密钥流一致性
            encryptPlainSegment.writeBytes(MsePeConstants.VC);
//            log.debug("Added VC (8 bytes 0x00) to encrypted segment");
            log.debug("添加 VC (8 bytes 0x00) to encrypted segment");

            // 2.2 crypto_provide：4 字节大端整数 → 告知 Server Client 支持的加密模式
            // 这里同时支持 RC4（0x02）和明文（0x01），按协议用 bit 标识
            int cryptoProvide = MsePeConstants.CRYPTO_RC4 | MsePeConstants.CRYPTO_PLAINTEXT;
            encryptPlainSegment.writeInt(cryptoProvide);
            log.debug("添加 crypto_provide (support RC4 + Plaintext): 0x{}", Integer.toHexString(cryptoProvide));

            // 2.3 len(PadC)：2 字节大端整数 + PadC：0~512 字节填充（协议推荐全 0，用于扩展）
            byte[] padC = MsePeConstants.generatePadData(); // 生成随机长度填充（0~512 字节）
            encryptPlainSegment.writeShort(padC.length);
            encryptPlainSegment.writeBytes(padC);
            log.debug("添加 PadC (length: {}, all 0x00): {}", padC.length, Hex.encodeHexString(padC));

            // 2.4 len(IA)：2 字节大端整数 + IA：初始数据（可内嵌 BT 标准握手消息，减少交互）
            //TODO : 实际开发中替换为 BT 标准握手消息（68 字节：19:BitTorrent protocol + 8 保留字节 + 20 infoHash + 20 PeerID）
            ByteBuf handshakeMessage = PeerMessageEncode.createHandshakeMessage(skey, NodeId.random().id);

            byte[] ia = ByteUtils.byteBuf2Bytes(handshakeMessage);
            //len(IA)
            encryptPlainSegment.writeShort(ia.length);
            //IA
            encryptPlainSegment.writeBytes(ia);
            log.debug("Added IA (initial data, length: {}): {}", ia.length, Hex.encodeHexString(ia));

            // ==================== 3. RC4 加密加密段（使用 Client 出站密钥流）====================
            log.debug("Encrypting Packet 3 encrypted segment with RC4");

            // 3.1 派生 RC4 密钥（协议要求：outboundKey = HASH("keyA" + S + SKEY)）
            byte[] outboundKey = MsePeConstants.deriveRc4Key(true, this.SBytes, this.skey);
            log.debug("Derived RC4 outbound key (HASH(\"keyA\" + S + SKEY)): {}", Hex.encodeHexString(outboundKey));

            // 3.2 初始化 RC4 加密器（自动丢弃前 1024 字节，符合协议安全要求）
            this.outboundCipher = new Rc4Cipher(outboundKey);
            // 3.3 初始化入站 RC4 加密器（用于解密 Server 回复的 Packet 4）
            byte[] inboundKey = MsePeConstants.deriveRc4Key(false, this.SBytes, this.skey);
            log.debug("Derived RC4 inbound key (HASH(\"keyB\" + S + SKEY)): {}", Hex.encodeHexString(inboundKey));
            this.inboundCipher = new Rc4Cipher(inboundKey);

            // 3.4 加密加密段明文
            byte[] encryptPlainData = new byte[encryptPlainSegment.readableBytes()];
            encryptPlainSegment.readBytes(encryptPlainData);
            byte[] encryptedData = this.outboundCipher.encrypt(encryptPlainData);
            log.debug("Encrypted segment length: {} (plaintext: {} → encrypted: {})",
                    encryptedData.length, encryptPlainData.length, encryptedData.length);

            // ==================== 4. 组装 Packet 3 并发送（验证段 + 加密段）====================
            ByteBuf packet3 = Unpooled.buffer();
            packet3.writeBytes(ByteUtils.byteBuf2Bytes(verifySegment)); // 验证段（40 字节明文）
            packet3.writeBytes(encryptedData); // 加密段（RC4 加密后）
            log.debug("Packet 3 assembled (total length: {} = 40 (verify) + {} (encrypted))",
                    packet3.readableBytes(), encryptedData.length);

            log.debug("Packet 3 length: {}", packet3.readableBytes());
            log.debug("Packet 3: {}", Hex.encodeHexString(ByteUtils.copyByteBuf2Bytes(packet3)));
            // 发送 Packet 3
            ctx.writeAndFlush(packet3);
            log.info("Client sent MSE/PE Packet 3 (encryption negotiation)");

            // ==================== 5. 释放缓冲区（避免内存泄漏）====================
            verifySegment.release();
            encryptPlainSegment.release();

        } catch (Exception e) {
            log.error("Failed to build and send Packet 3", e);
            fail("Send Packet 3 failed: " + e.getMessage());
        }
    }

    /**
     * Client 处理 Server 发送的 Packet 4（握手响应）
     */
    private void handleClientReceivePacket4(ByteBuf data) {
        // 1. 解密 Packet 4（使用 Client 入站加密器）
        byte[] encryptedData = new byte[data.readableBytes()];
        data.readBytes(encryptedData);

        byte[] decryptedData = inboundCipher.encrypt(encryptedData);
        ByteBuf decryptedBuf = Unpooled.wrappedBuffer(decryptedData);

        // 2. 验证 VC（8 字节全 0）
        byte[] vc = new byte[8];
        decryptedBuf.readBytes(vc);
        if (!java.util.Arrays.equals(vc, MsePeConstants.VC)) {
            fail("VC verify failed");
            return;
        }

        // 3. 解析 crypto_select（Server 选定的加密模式）
        selectedCryptoMode = decryptedBuf.readInt();
        if ((selectedCryptoMode & (MsePeConstants.CRYPTO_RC4 | MsePeConstants.CRYPTO_PLAINTEXT)) == 0) {
            fail("Invalid crypto select mode: " + selectedCryptoMode);
            return;
        }

        // 4. 处理 PadD（仅同步密钥流，丢弃内容）
        int padDLength = decryptedBuf.readShort();
        if (padDLength > 0) {
            decryptedBuf.skipBytes(padDLength);
        }

        // 5. 握手完成，回调结果
        state = HandshakeState.HANDSHAKE_COMPLETED;
        callback.onSuccess(selectedCryptoMode, outboundCipher, inboundCipher, new byte[0]);
    }

    /**
     * Server 发送 Packet 4（加密响应）
     */
    private void sendServerPacket4() {
        // 1. 构建 Packet 4 明文内容
        ByteBuf plainBuf = io.netty.buffer.Unpooled.buffer();
        plainBuf.writeBytes(MsePeConstants.VC); // VC（8 字节全 0）
        plainBuf.writeInt(selectedCryptoMode); // 选定的加密模式
        byte[] padD = MsePeConstants.generatePadData();
        plainBuf.writeShort(padD.length); // len(PadD)
        plainBuf.writeBytes(padD); // PadD

        // 2. RC4 加密
        byte[] plainData = new byte[plainBuf.readableBytes()];
        plainBuf.readBytes(plainData);
        byte[] encryptedData = outboundCipher.encrypt(plainData);

        // 3. 发送 Packet 4
        ctx.writeAndFlush(io.netty.buffer.Unpooled.wrappedBuffer(encryptedData));
    }

    /**
     * 构建公钥 Packet（Packet 1/2：公钥 + 填充数据）
     */
    private ByteBuf buildPublicKeyPacket(byte[] publicKey, byte[] pad) {
        ByteBuf buf = io.netty.buffer.Unpooled.buffer();
        buf.writeBytes(publicKey); // 96 字节公钥
        buf.writeBytes(pad); // 0~512 字节填充
        return buf;
    }

    /**
     * 字节数组异或运算
     */
    private byte[] xor(byte[] a, byte[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException("XOR operands must have the same length");
        }
        byte[] result = new byte[a.length];
        for (int i = 0; i < a.length; i++) {
            result[i] = (byte) (a[i] ^ b[i]);
        }
        return result;
    }

    /**
     * 握手失败
     */
    private void fail(String reason) {
        state = HandshakeState.HANDSHAKE_FAILED;
        callback.onFailure(new Exception("MSE/PE handshake failed: " + reason));
        // 关闭通道
        ctx.close();
    }

    /**
     * 握手结果回调接口
     */
    public interface MsePeHandshakeCallback {
        /**
         * 握手成功
         *
         * @param cryptoMode     协商后的加密模式（CRYPTO_PLAINTEXT/CRYPTO_RC4）
         * @param outboundCipher 出站加密器（发送数据时使用）
         * @param inboundCipher  入站解密器（接收数据时使用）
         * @param initialData    初始数据（如 BT 握手消息）
         */
        void onSuccess(int cryptoMode, Rc4Cipher outboundCipher, Rc4Cipher inboundCipher, byte[] initialData);

        /**
         * 握手失败
         *
         * @param cause 失败原因
         */
        void onFailure(Throwable cause);
    }
}
