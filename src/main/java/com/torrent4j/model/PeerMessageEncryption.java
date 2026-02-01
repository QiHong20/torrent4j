package com.torrent4j.model;

import com.torrent4j.encryption.MsePeConstants;
import com.torrent4j.encryption.Rc4Cipher;
import com.torrent4j.enums.MseHandshakeState;
import com.torrent4j.exception.MsePacket3VerifyException;
import com.torrent4j.exception.MseVCVerifyException;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.utils.BigIntegers;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.PeerMessageEncode;
import com.torrent4j.utils.TorrentUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.binary.Hex;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ScheduledFuture;

/**
 * 节点消息加解密对象
 * <a href="https://jwodder.github.io/kbits/posts/bt-encrypt/">参考资料</a>
 */
@Slf4j
public class PeerMessageEncryption {
    /**
     * 任务管理器
     */
    private final TaskManager taskManager;


    private byte[] SKEY; // 共享密钥（种子 infoHash，20 字节）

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

    /**
     * 0x01 明文
     * 0x02 RC4
     */
    @Getter
    private int selectedCryptoMode; // 协商后的加密模式

    /**
     * 当前状态
     */
    @Getter
    private MseHandshakeState state;
    /**
     * 剩余的padding字节数
     */
    @Getter
    @Setter
    private int restPaddingLength = 0;

    @Getter
    private ByteBuf tempBuf = Unpooled.buffer();


    @Getter
    @Setter
    private ScheduledFuture scheduledFuture;

    /**
     * 全文
     */
    public boolean isRc4() {
        return this.selectedCryptoMode == 0x02;
    }

    /**
     * 明文
     */
    public boolean isPlainText() {
        return this.selectedCryptoMode == 0x01;
    }

    public PeerMessageEncryption(TaskManager taskManager, byte[] SKEY) {
        this.taskManager = taskManager;
        this.SKEY = SKEY;
        this.init();
    }

    protected void init() {

        //The client generates a random integer Xa to use as its private key for this connection only. Xa must be at least 128 bits long; using more than 180 bits is not believed to add further security. 160 bits is recommended.
        //=============================== 1. 生成私钥 (随机160位私钥)
        this.Xa = MsePeConstants.generatePrivateKey();
        //The client calculates its public key: Ya = pow(G, Xa) mod P.
        //===================================计算公钥(Ya = pow(G, Xa) mod P
        this.Ya = MsePeConstants.generatePublicKey(Xa);

        state = MseHandshakeState.INIT;


    }

    public void sendPacket1(Channel channel, PendingPeer pendingPeer, byte[] peerId) {
        //The client sends packet 1: Ya encoded as a 96-byte (768-bit) big-endian integer, followed by a string of random bytes with a randomly-chosen length from 0 to 512.
        //=========================== 2. 发送 Packet 1（公钥 + 随机填充）
//        byte[] pad = MsePeConstants.generatePadData();
        byte[] pad = MsePeConstants.generatePadData(200);
        ByteBuf packet1 = this.buildPublicKeyPacket(Ya, pad);
//        ByteBuf packet1 = this.buildPublicKeyPacket(Ya, new byte[0]);
        if (taskManager.printMseLog()) {
            log.debug("[mse] role:{},发送{}  packet1 消息 ,length:{}", pendingPeer.getRole(), pendingPeer.getIpPort(), packet1.readableBytes());
        }
        MseHandshakeMessage msg = new MseHandshakeMessage(packet1, peerId, pendingPeer);
        channel.writeAndFlush(msg);
        state = MseHandshakeState.WAITING_FOR_PUBLIC_KEY;

        /// ////////////////////////////////////模拟packet1 pad 分两次发送////////////////////////////////////////////////////////
//        try {
//            Thread.sleep(500);
//        } catch (InterruptedException e) {
//            throw new RuntimeException(e);
//        }
//
//        byte[] pad2 = MsePeConstants.generatePadData(100);
//        log.info("发送第二个packet1 pad ,length:{}", pad2.length);
//        MseHandshakeMessage msgPad = new MseHandshakeMessage(Unpooled.wrappedBuffer(pad2), peerId, pendingPeer);
//        channel.writeAndFlush(msgPad);
//
//        try {
//            Thread.sleep(500);
//        } catch (InterruptedException e) {
//            throw new RuntimeException(e);
//        }
//
//        byte[] pad3 = MsePeConstants.generatePadData(100);
//        log.info("发送第3个packet1 pad ,length:{}", pad2.length);
//        MseHandshakeMessage msgPad3 = new MseHandshakeMessage(Unpooled.wrappedBuffer(pad3), peerId, pendingPeer);
//        channel.writeAndFlush(msgPad3);
        /// ////////////////////////////////////////////////////////////////////////////////////////////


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
     * client发送packet3
     * <a href="https://jwodder.github.io/kbits/posts/bt-encrypt/">参考资料</a>
     *
     */
    private void sendPacket3(Channel channel, PendingPeer pendingPeer, byte[] peerId) {

        // 前置校验：确保共享密钥已初始化（双重防护）
        if (this.SBytes == null || this.SBytes.length != 96) {
            log.error("[mse]Shared secret S is not initialized or invalid (must be 96 bytes)");
            return;
        }
        if (this.SKEY == null || this.SKEY.length != 20) {
            log.error("[mse]SKEY (infoHash) 错误，必须20个字节");
            return;
        }

        try {
            // ==================== 1. 构建验证段（40 字节明文，Server 用于验证 S 和 SKEY）====================
            if (taskManager.printMseLog()) {
                log.debug("[mse]Building Packet 3 verify segment (40 bytes plaintext)");
            }
            // 1.1 前 20 字节：HASH("req1" + S) → 用于 Server 验证共享密钥 S 一致性
            byte[] req1Hash = MsePeConstants.sha1(MsePeConstants.REQ1, this.SBytes);
            if (taskManager.printMseLog()) {
                log.debug("[mse]生成 req1Hash (HASH(\"req1\" + S)): {}", Hex.encodeHexString(req1Hash));
            }
            // 1.2 后 20 字节：HASH("req2" + SKEY) XOR HASH("req3" + S) → 用于 Server 验证 SKEY（infoHash）
            byte[] req2Hash = MsePeConstants.sha1(MsePeConstants.REQ2, this.SKEY); // SKEY = infoHash（20 字节）
            if (taskManager.printMseLog()) {
                log.debug("[mse]生成 req2Hash (HASH(\"req2\" + SKEY)  {}", Hex.encodeHexString(req2Hash));
                log.debug("[mse]执行HASH(\"req3\" + S))");
            }
            byte[] req3Hash = MsePeConstants.sha1(MsePeConstants.REQ3, this.SBytes);
            byte[] req2XorReq3 = ByteUtils.xor(req2Hash, req3Hash); // 异或运算
            if (taskManager.printMseLog()) {
                log.debug("[mse]生成 req2Hash XOR req3Hash: {}", Hex.encodeHexString(req2XorReq3));
            }
            // 验证段组装（40 字节 = req1Hash + req2XorReq3）
            ByteBuf verifySegment = Unpooled.buffer(40);
            verifySegment.writeBytes(req1Hash);
            verifySegment.writeBytes(req2XorReq3);

            // ==================== 2. 构建加密段明文（未加密前的原始内容）====================
            if (taskManager.printMseLog()) {
                log.debug("[mse]构建加密段明文（未加密前的原始内容");
            }
            ByteBuf encryptPlainSegment = Unpooled.buffer();
            // 2.1 VC：8 字节全 0 → 用于 Server 验证 RC4 密钥流一致性
            encryptPlainSegment.writeBytes(MsePeConstants.VC);
            if (taskManager.printMseLog()) {
                log.debug("[mse]Added VC (8 bytes 0x00) to encrypted segment");
                log.debug("[mse]添加 VC (8 bytes 0x00) to encrypted segment");
            }
            // 2.2 crypto_provide：4 字节大端整数 → 告知 Server Client 支持的加密模式
            // 这里同时支持 RC4（0x02）和明文（0x01），按协议用 bit 标识
            int cryptoProvide = MsePeConstants.CRYPTO_RC4 | MsePeConstants.CRYPTO_PLAINTEXT;
//            int cryptoProvide = MsePeConstants.CRYPTO_PLAINTEXT;
//            int cryptoProvide = MsePeConstants.CRYPTO_RC4 ;
            encryptPlainSegment.writeInt(cryptoProvide);
            if (taskManager.printMseLog()) {
                log.debug("[mse]添加 crypto_provide (support RC4 + Plaintext): 0x{}", Integer.toHexString(cryptoProvide));
            }
            // 2.3 len(PadC)：2 字节大端整数 + PadC：0~512 字节填充（协议推荐全 0，用于扩展）
            byte[] padC = MsePeConstants.generatePadData(); // 生成随机长度填充（0~512 字节）
            encryptPlainSegment.writeShort(padC.length);
            encryptPlainSegment.writeBytes(padC);
            if (taskManager.printMseLog()) {

                log.debug("[mse]添加 PadC (length: {}, all 0x00): {}", padC.length, Hex.encodeHexString(padC));
            }
            // 2.4 len(IA)：2 字节大端整数 + IA：初始数据（可内嵌 BT 标准握手消息，减少交互）
            ByteBuf handshakeMessage = PeerMessageEncode.createHandshakeMessage(SKEY, peerId);

            byte[] ia = ByteUtils.byteBuf2Bytes(handshakeMessage);
            //len(IA)
            encryptPlainSegment.writeShort(ia.length);
            //IA
            encryptPlainSegment.writeBytes(ia);

            if (taskManager.printMseLog()) {
                log.debug("[mse]Added IA (initial data, length: {}): {}", ia.length, Hex.encodeHexString(ia));
            }
            // ==================== 3. RC4 加密加密段（使用 Client 出站密钥流）====================
            if (taskManager.printMseLog()) {
                log.debug("[mse]Encrypting Packet 3 encrypted segment with RC4");
            }
            // 3.1 派生 RC4 密钥（协议要求：outboundKey = HASH("keyA" + S + SKEY)）
            byte[] outboundKey = MsePeConstants.deriveRc4Key(true, this.SBytes, this.SKEY);
            if (taskManager.printMseLog()) {

                log.debug("[mse]Derived RC4 outbound key (HASH(\"keyA\" + S + SKEY)): {}", Hex.encodeHexString(outboundKey));
            }
            // 3.2 初始化 RC4 加密器（自动丢弃前 1024 字节，符合协议安全要求）
            this.outboundCipher = new Rc4Cipher(outboundKey);
            // 3.3 初始化入站 RC4 加密器（用于解密 Server 回复的 Packet 4）
            byte[] inboundKey = MsePeConstants.deriveRc4Key(false, this.SBytes, this.SKEY);
            if (taskManager.printMseLog()) {
                log.debug("[mse]Derived RC4 inbound key (HASH(\"keyB\" + S + SKEY)): {}", Hex.encodeHexString(inboundKey));
            }
            this.inboundCipher = new Rc4Cipher(inboundKey);

            // 3.4 加密加密段明文
            byte[] encryptPlainData = new byte[encryptPlainSegment.readableBytes()];
            encryptPlainSegment.readBytes(encryptPlainData);
            byte[] encryptedData = this.outboundCipher.encrypt(encryptPlainData);
            if (taskManager.printMseLog()) {

                log.debug("[mse]Encrypted segment length: {} (plaintext: {} → encrypted: {})",
                        encryptedData.length, encryptPlainData.length, encryptedData.length);
            }
            // ==================== 4. 组装 Packet 3 并发送（验证段 + 加密段）====================
            ByteBuf packet3 = Unpooled.buffer();
            packet3.writeBytes(verifySegment); // 验证段（40 字节明文）
            packet3.writeBytes(encryptedData); // 加密段（RC4 加密后）
            if (taskManager.printMseLog()) {
                log.debug("[mse]Packet 3 assembled (total length: {} = 40 (verify) + {} (encrypted))",
                        packet3.readableBytes(), encryptedData.length);
                log.debug("[mse]Packet 3 length: {}", packet3.readableBytes());
                log.debug("[mse]Packet 3: {}", Hex.encodeHexString(ByteUtils.copyByteBuf2Bytes(packet3)));
            }

            // 发送 Packet 3


//            byte[] mseHandshakeBytes = new byte[packet3.readableBytes() - 68];
//            packet3.readBytes(mseHandshakeBytes);
//            byte[] handshake = new byte[68];
//            packet3.readBytes(handshake);
//            packet3.release();
//
//            channel.writeAndFlush(new MseHandshakeMessage(Unpooled.wrappedBuffer(mseHandshakeBytes), peerId, pendingPeer));
//            channel.writeAndFlush(new MseHandshakeMessage(Unpooled.wrappedBuffer(handshake), peerId, pendingPeer));

            MseHandshakeMessage mseHandshakeMessagePacket3 = new MseHandshakeMessage(packet3, peerId, pendingPeer);
            channel.writeAndFlush(mseHandshakeMessagePacket3);

            if (taskManager.printMseLog()) {
                log.debug("[mse]{} 发送 MSE/PE Packet 3 to {},length: {}", pendingPeer.getRole(), pendingPeer.getIpPort(), packet3.readableBytes());
            }
            // ==================== 5. 释放缓冲区（避免内存泄漏）====================
            verifySegment.release();
            encryptPlainSegment.release();

        } catch (Exception e) {
            log.error("[mse]Failed to build and send Packet 3", e);
        }
    }

    /**
     * Server 发送 Packet 4（加密响应）
     */
    private void sendServerPacket4(Channel channel, PendingPeer pendingPeer, byte[] peerId) {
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
        ByteBuf byteBuf = Unpooled.wrappedBuffer(encryptedData);
        MseHandshakeMessage mseHandshakeMessage = new MseHandshakeMessage(byteBuf, peerId, pendingPeer);
        channel.writeAndFlush(mseHandshakeMessage);
    }


    public byte[] decrypt(byte[] data) {
        return inboundCipher.encrypt(data);
    }

    public byte[] encrypt(byte[] data) {
        return outboundCipher.encrypt(data);
    }

    public void onPacket1(Channel channel, ByteBuf data, PendingPeer pendingPeer, byte[] peerId) {
        // 1. 校验 Packet 1 长度（96~608 字节）
        int dataLen = data.readableBytes();
        if (dataLen < 96 || dataLen > 96 + MsePeConstants.MAX_PAD_LENGTH) {
            if (taskManager.printMseLog()) {
                log.debug("[mse] Packet 1 length not in range [96, 608]: {}", dataLen);
            }
            return;
        }
        if (taskManager.printMseLog()) {
            log.debug("[mse]role:{} 收到Packet1, length is {}", pendingPeer.getRole(), dataLen);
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
        if (taskManager.printMseLog()) {
            log.debug("[mse] role:{} 生成共享密钥：,剩余{}字节", pendingPeer.getRole(), data.readableBytes());
        }

//        byte[] padding = new byte[data.readableBytes()];
//        data.readBytes(padding);

        // 5. 发送 Packet 2（Server 公钥 + 随机填充）
        byte[] pad = MsePeConstants.generatePadData();
        ByteBuf packet2 = buildPublicKeyPacket(Ya, pad);
        MseHandshakeMessage msg = new MseHandshakeMessage(packet2, peerId, pendingPeer);
        channel.writeAndFlush(msg);
        // 6. 更新状态
        state = MseHandshakeState.PUBLIC_KEY_EXCHANGED;
        if (taskManager.printMseLog()) {
            log.debug("[mse] role:{} 发送Packet2, length is {}", pendingPeer.getRole(), packet2.readableBytes());
        }

//        ///////////////////////////////////////模拟分两次发送packet2 pad的情况/////////////////////////////////////////////////////////////
//        byte[] pad2 = MsePeConstants.generatePadData();
//        MseHandshakeMessage msgPad = new MseHandshakeMessage(Unpooled.wrappedBuffer(pad2), peerId, pendingPeer);
//        channel.writeAndFlush(msgPad);
//        /// ////////////////////////////////////////////////////////////////////////////////////////////////////

    }

    /**
     * 收到packet2 （公钥
     */
    public void onPacket2(Channel channel, ByteBuf data, PendingPeer pendingPeer, byte[] peerId) {
        int dataLen = data.readableBytes();
        if (taskManager.printMseLog()) {
            log.debug("[mse]Client 处理 Packet 2 {}( length: {})", pendingPeer.getIpPort(), dataLen);
        }
        if (dataLen > 96 + MsePeConstants.MAX_PAD_LENGTH) {
            log.warn("[mse]异常的packet2 长度，超过了最大值{}", 96 + MsePeConstants.MAX_PAD_LENGTH);
        }
        // 2. 校验 Packet 2 长度（协议要求：96 字节公钥 + 0~512 字节填充 → 总长度 96~608）
        if (dataLen < 96) {
//            log.warn("[mse]{}:{}错误的 Packet 2 长度: {} (must be 96~608),等待下次", pendingPeer.getIp(), pendingPeer.getPort(), dataLen);
            return;
        }


        try {
            // 3. 提取 Server 公钥 Yb（前 96 字节）→ 协议步骤：extracts Yb from the first 96 bytes of packet 2
            byte[] serverPublicKey = new byte[96];
            data.readBytes(serverPublicKey);

            // 4. 校验私钥是否存在（理论上 Client 发送 Packet 1 时已生成，双重防护）
            if (this.Xa == null) {
                log.error("[mse]Client private key Xa is null when handling Packet 2");
                return;
            }
            // 5. 计算 Diffie-Hellman 共享密钥 S → 协议步骤：computes S = pow(Yb, Xa) mod P
            this.S = MsePeConstants.calculateSharedSecret(Xa, serverPublicKey);
//            log.debug("[mse]计算 Diffie-Hellman 共享密钥 S");

            // 6. 安全丢弃私钥 Xa → 协议步骤：Xa is then securely discarded（置为 null 让 GC 回收，避免内存残留）
            this.Xa = null;

            // 7. S 编码为 96 字节大端整数 → 协议步骤：S is encoded as a 96-byte big-endian integer
            //客户端从数据包2的前96个字节中提取Yb，并计算迪菲-赫尔曼共享密钥：S = pow(Yb, Xa) mod P。然后，Xa被安全丢弃。
//            this.sharedSecretBytes = MsePeConstants.toFixedLengthBytes(S, 96);
            this.SBytes = BigIntegers.encodeUnsigned(S, 96);
//            log.debug("[mse]共享密钥 S 编码为96位:{}", ByteUtils.bytes2HexString(SBytes));

            // 8. 读取并丢弃 Packet 2 中的填充数据（仅同步通道，无实际意义）
            int padLength = dataLen - 96;
            if (padLength > 0) {
                pendingPeer.getConnectionAttempt().setAttemptPacket2Bytes(padLength);
//                log.debug("[mse]Packet 2 pad data: {}", s);
                data.skipBytes(padLength);
//                log.debug("[mse]Discarded Packet 2 pad data (length: {})", padLength);
            }

            // 9. 发送 Packet 3（触发加密器初始化 + 加密协商）
            this.sendPacket3(channel, pendingPeer, peerId);
            if (taskManager.printMseLog()) {
                log.debug("[mse]Client on Packet 2 发送 Packet 3 {} ", pendingPeer.getIpPort());
            }

        } catch (Exception e) {
            log.error("[mse]Failed to process Packet 2", e);
        }
        state = MseHandshakeState.PUBLIC_KEY_EXCHANGED;


    }

    /**
     * Server 处理 Client 发送的 Packet 3（加密协商与验证）
     */
    public byte[] onPacket3(Channel channel, ByteBuf data, List<byte[]> infoHashList, PendingPeer pendingPeer, byte[] peerId) {
        if (taskManager.printMseLog()) {
            log.debug("[mse]服务端收到Packet3, length is {}", data.readableBytes());
        }
        // 2. 验证 req1 哈希（HASH("req1" + S)）
        byte[] expectedReq1Hash = MsePeConstants.sha1(MsePeConstants.REQ1, SBytes);
        byte[] receiveReq1Hash = new byte[20];
        byte[] total = ByteUtils.copyByteBuf2Bytes(data);
        while (true) {
            if (pendingPeer.getAttemptPacket1Bytes() > 512) {
                log.error("[mse]服务端收到：{}，Packet3 填充数据超过了512字节,mse 握手失败,剩余数据数量:{}", pendingPeer.getIpPort(), data.readableBytes());
                log.error("总数据:{}", ByteUtils.bytes2HexString(total));
                log.error("剩余数据:{}", ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(data)));
                log.error("expectedReq1Hash:{}", ByteUtils.bytes2HexString(expectedReq1Hash));

                throw new MsePacket3VerifyException("Packet 3 填充数据超过了512字节,mse 握手失败");
            }
            // 1. 提取验证段（前 40 字节）
            if (data.readableBytes() < 40) {
                if (taskManager.printMseLog()) {
                    log.debug("[mse]{} role is {}, Packet 3 too short (missing verify segment)", pendingPeer.getIpPort(), pendingPeer.getRole());
                }
                return null;
            }
            data.markReaderIndex();

            data.readBytes(receiveReq1Hash);
            //明文握手则直接返回走明文握手逻辑
            if (TorrentUtils.isPlainHandshake(receiveReq1Hash)) {
                log.warn("onPacket3 出现明文握手,{},role is {}", pendingPeer.getIpPort(), pendingPeer.getRole());
                if (data.readableBytes() < 48) {
                    data.resetReaderIndex();
                    return null;
                } else {
                    byte[] restByte = new byte[48];
                    data.readBytes(restByte);
                    return ByteUtils.concat(receiveReq1Hash, restByte);
                }
            }
            if (Arrays.equals(receiveReq1Hash, expectedReq1Hash)) {
                break;
            } else {
                data.resetReaderIndex();
                data.skipBytes(1);
                pendingPeer.setAttemptPacket1Bytes(pendingPeer.getAttemptPacket1Bytes() + 1);
            }
        }
        byte[] req2XorReq3 = new byte[20];
        data.readBytes(req2XorReq3);

        if (taskManager.printMseLog()) {
            log.debug("[mse]收到req1Hash (HASH(\"req1\" + S)):{}", ByteUtils.bytes2HexString(receiveReq1Hash));
            log.debug("[mse]收到req2Hash XOR req3Hash:{}", ByteUtils.bytes2HexString(req2XorReq3));
        }

        // 3. 验证 SKEY（infoHash 一致性）
        byte[] req3Hash = MsePeConstants.sha1(MsePeConstants.REQ3, SBytes);
        byte[] expectedReq2Hash = ByteUtils.xor(req2XorReq3, req3Hash);

        List<byte[]> list = infoHashList.stream().filter(v -> Arrays.equals(expectedReq2Hash, MsePeConstants.sha1(MsePeConstants.REQ2, v))).toList();
        if (list.isEmpty()) {
            log.debug("未找到匹配的Infohash:{}", ByteUtils.bytes2HexString(expectedReq2Hash));
            return null;
        }
        pendingPeer.setFileNodeId(list.get(0));
        this.SKEY = list.get(0);

        // 4. 初始化 RC4 加密器（Server 与 Client 反向）
        byte[] inboundKey = MsePeConstants.deriveRc4Key(true, SBytes, SKEY); // 接收 Client 数据的密钥
        byte[] outboundKey = MsePeConstants.deriveRc4Key(false, SBytes, SKEY); // 发送给 Client 数据的密钥
        this.inboundCipher = new Rc4Cipher(inboundKey);
        this.outboundCipher = new Rc4Cipher(outboundKey);

        // 5. 解密 Packet 3 加密段
        byte[] encryptedData = new byte[data.readableBytes()];
        data.readBytes(encryptedData);
        if (inboundCipher == null) {
            log.warn("{} inboundCipher is null, 无法解密Packet3,", pendingPeer.getIpPort());
        }
        byte[] decryptedData = inboundCipher.encrypt(encryptedData);
        ByteBuf decryptedBuf = Unpooled.wrappedBuffer(decryptedData);

        // 6. 验证 VC（8 字节全 0）
        byte[] vc = new byte[8];
        decryptedBuf.readBytes(vc);
        if (!Arrays.equals(vc, MsePeConstants.VC)) {
            log.error("[mse]VC verify failed");
            throw new MseVCVerifyException();
        }

        // 7. 解析 crypto_provide（Client 支持的加密模式）
        int cryptoProvide = decryptedBuf.readInt();
        if ((cryptoProvide & MsePeConstants.CRYPTO_RC4) != 0) {
            selectedCryptoMode = MsePeConstants.CRYPTO_RC4; // 优先选择 RC4 模式
        } else if ((cryptoProvide & MsePeConstants.CRYPTO_PLAINTEXT) != 0) {
            selectedCryptoMode = MsePeConstants.CRYPTO_PLAINTEXT; // 降级为明文模式
        } else {
            log.error("[mse]No supported crypto mode");
            return null;
        }

        // 8. 处理 PadC（仅同步密钥流，丢弃内容）
        int padCLength = decryptedBuf.readShort();
        if (padCLength > 0) {
            if (padCLength > decryptedBuf.readableBytes()) {
                log.error("[mse]异常情况，padding不足");
            }
            decryptedBuf.skipBytes(padCLength);
        }
        byte[] ia = null;
        if (decryptedBuf.readableBytes() >= 2) {
            // 9. 解析初始数据 IA（BT 握手消息）
            int iaLength = decryptedBuf.readShort();

            if (decryptedBuf.readableBytes() < iaLength) {
                log.debug("[mse]异常情况，{},iaLength不足,iaLength:{},剩余字节数：{},infoHash:{}", pendingPeer.getIpPort(), iaLength, decryptedBuf.readableBytes(), pendingPeer.getFileNodeId() != null ? ByteUtils.bytes2HexString(pendingPeer.getFileNodeId()) : "");
            } else {
                ia = new byte[iaLength];
                //TODO 该处会有字节不够的情况
                decryptedBuf.readBytes(ia);
            }
        } else {
            log.warn("[mse]异常情况，{},未找到ia,剩余字节数：{},infoHash:{}", pendingPeer.getIpPort(), decryptedBuf.readableBytes(), pendingPeer.getFileNodeId() != null ? ByteUtils.bytes2HexString(pendingPeer.getFileNodeId()) : "");
        }
        decryptedBuf.release();

        // 10. 发送 Packet 4（Server 响应）
        sendServerPacket4(channel, pendingPeer, peerId);
        // 11. 握手完成，回调结果
        state = MseHandshakeState.HANDSHAKE_COMPLETED;
        return ia;
    }

    /**
     * 收到packet3 ，同时解析出了真实的handshake
     * RC4(VC + crypto_select + len(PadD) + PadD)
     */
    public void onPacket4(ByteBuf data, PendingPeer pendingPeer) {
        // 1. 解密 Packet 4（使用 Client 入站加密器）
//        byte[] encryptedData = new byte[data.readableBytes()];
        //RC4(VC + crypto_select + len(PadD) + PadD) 8+4+2+n
        byte[] encryptedData = new byte[8 + 4 + 2];
        byte[] decryptedData;
        Rc4Cipher temp;
        while (true) {
            temp = inboundCipher.copy();
            data.markReaderIndex();
            //添加一个终止条件，pad 最多512字节
            if (pendingPeer.getConnectionAttempt().getAttemptPacket2Bytes() > 512) {
                log.error("[mse]异常情况，{},packet4 解密失败,pad大小：{},infoHash:{}", pendingPeer.getIpPort(), pendingPeer.getConnectionAttempt().getAttemptPacket2Bytes(), pendingPeer.getFileNodeId() != null ? ByteUtils.bytes2HexString(pendingPeer.getFileNodeId()) : "");
                throw new MseVCVerifyException();
            }

            if (data.readableBytes() < 14) {
                return;
            }
            data.readBytes(encryptedData);

            decryptedData = temp.encrypt(encryptedData);


            // 2. 验证 VC（8 字节全 0）
            byte[] vc = Arrays.copyOfRange(decryptedData, 0, 8);
            if (!Arrays.equals(vc, MsePeConstants.VC)) {
                //往后读一位
                data.resetReaderIndex();
                data.readByte();
                pendingPeer.getConnectionAttempt().setAttemptPacket2Bytes(pendingPeer.getConnectionAttempt().getAttemptPacket2Bytes() + 1);
            } else {
                if (taskManager.printMseLog()) {
                    log.debug("[mse]vc验证成功,pad大小:{}", pendingPeer.getConnectionAttempt().getAttemptPacket2Bytes());
                }
                break;
            }
        }
        data.markReaderIndex();
        ByteBuf decryptedBuf = Unpooled.wrappedBuffer(Arrays.copyOfRange(decryptedData, 8, 14));
        inboundCipher = temp;
        inboundCipher.clearInitKye();

        // 3. 解析 crypto_select（Server 选定的加密模式）
        selectedCryptoMode = decryptedBuf.readInt();
        if ((selectedCryptoMode & (MsePeConstants.CRYPTO_RC4 | MsePeConstants.CRYPTO_PLAINTEXT)) == 0) {
            throw new RuntimeException("解密异常");
        }
        if (taskManager.printMseLog()) {
            log.debug("[mse] 握手完成，收到加密方式为:{}：{}", selectedCryptoMode == 0x01 ? "明文" : "密文", selectedCryptoMode);
        }
        // 4. 处理 PadD（仅同步密钥流，丢弃内容）
        int padDLength = decryptedBuf.readShort();
        if (padDLength > 0) {
            if (padDLength > data.readableBytes()) {
                //不足
            }


            byte[] padding = new byte[Math.min(padDLength, data.readableBytes())];
            this.restPaddingLength = padDLength - data.readableBytes();
            data.readBytes(padding);
            //读取pad并且解密
            inboundCipher.encrypt(padding);
//            log.info("[mse]padding data is {}", ByteUtils.bytes2HexString(padding));
        }
        state = MseHandshakeState.HANDSHAKE_COMPLETED;
        decryptedBuf.release();

    }


}
