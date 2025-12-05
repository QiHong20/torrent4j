package com.torrent4j.encryptor;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Random;

public class MSEPEEncryptor {
    // MSE/PE 固定 DH 参数（g=2，p=1024位大素数）
    private static final BigInteger DH_G = BigInteger.valueOf(2);
    private static final BigInteger DH_P = new BigInteger(
            "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD129024E088A67CC74020BBEA63B139B22514A08798E3404DDEF9519B3CD3A431B302B0A6DF25F14374FE1356D6D51C245E485B576625E7EC6F44C42E9A637ED6B0BFF5CB6F406B7EDEE386BFB5A899FA5AE9F24117C4B1FE649286651ECE45B3DC2007CB8A163BF0598DA48361C55D39A69163FA8FD24CF5F83655D23DCA3AD961C62F356208552BB9ED529077096966D670C354E4ABC9804F1746C08CA18217C32905E462E36CE3BE39E772C180E86039B2783A2EC07A28FB5C55DF06F4C52C9DE2BCBF6955817183995497CEA956AE515D2261898FA051015728E5A8AACAA68FFFFFFFFFFFFFFFF",
            16
    );

    // 随机填充长度（MSE/PE 要求）
    private static final int PADDING_LENGTH = 512;
    private final byte[] infoHash; // 种子的 info_hash（核心，用于密钥推导）
    private final Random random = new Random();

    public MSEPEEncryptor(byte[] infoHash) {
        this.infoHash = infoHash;
    }

    // 生成 DH 私钥/公钥
    private BigInteger[] generateDHKeyPair() {
        // 随机生成私钥（1024位以内）
        BigInteger privateKey = new BigInteger(1023, random);
        // 计算公钥：Ya = g^a mod p
        BigInteger publicKey = DH_G.modPow(privateKey, DH_P);
        return new BigInteger[]{privateKey, publicKey};
    }

    // 用对方公钥 + 本地私钥计算共享密钥 S
    private byte[] calculateSharedSecret(BigInteger peerPublicKey, BigInteger localPrivateKey) {
        // S = Yb^a mod p（主动方）/ Ya^b mod p（被动方）
        BigInteger sharedSecret = peerPublicKey.modPow(localPrivateKey, DH_P);
        // 转换为字节数组（补零到 128 字节，MSE/PE 要求）
        byte[] sBytes = sharedSecret.toByteArray();
        byte[] paddedS = new byte[128];
        System.arraycopy(sBytes, 0, paddedS, 128 - sBytes.length, sBytes.length);
        return paddedS;
    }

    // 从共享密钥 S 推导 RC4 密钥（SKEY = SHA1(S + info_hash)）
    private SecretKeySpec deriveRC4Key(byte[] sharedSecret) throws NoSuchAlgorithmException {
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        sha1.update(sharedSecret);
        sha1.update(infoHash);
        byte[] rc4Key = sha1.digest(); // SHA1 输出 20 字节，符合 RC4 密钥长度
        return new SecretKeySpec(rc4Key, "RC4");
    }

    // 初始化 RC4 并丢弃前 1024 字节（安全处理）
    private Cipher initRC4(SecretKeySpec rc4Key, boolean isEncrypt) throws Exception {
        Cipher rc4 = Cipher.getInstance("RC4"); // Java 中 RC4 对应 "RC4" 算法
        rc4.init(isEncrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE, rc4Key);
        // 丢弃前 1024 字节（写入空数据，消耗初始密钥流）
        rc4.update(new byte[1024]);
        return rc4;
    }

    // 生成加密验证包（MSE/PE 要求的 HASH 校验）
    private byte[] generateAuthPacket(byte[] sharedSecret) throws NoSuchAlgorithmException {
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        // HASH1 = SHA1("req1" + S)
        sha1.update("req1".getBytes());
        sha1.update(sharedSecret);
        byte[] hash1 = sha1.digest();

        // HASH2 = SHA1("req2" + SKEY)，SKEY 是 deriveRC4Key 的结果
        SecretKeySpec skey = deriveRC4Key(sharedSecret);
        sha1.reset();
        sha1.update("req2".getBytes());
        sha1.update(skey.getEncoded());
        byte[] hash2 = sha1.digest();

        // HASH3 = SHA1("req3" + S)
        sha1.reset();
        sha1.update("req3".getBytes());
        sha1.update(sharedSecret);
        byte[] hash3 = sha1.digest();

        // 验证包 = HASH1 + (HASH2 XOR HASH3)
        byte[] authPacket = new byte[20 + 20];
        System.arraycopy(hash1, 0, authPacket, 0, 20);
        for (int i = 0; i < 20; i++) {
            authPacket[20 + i] = (byte) (hash2[i] ^ hash3[i]);
        }
        return authPacket;
    }


//TODO    // 处理 Peer 的 e=1，发起加密连接
//    public void connectWithMSEPE(String peerIp, int peerPort) throws Exception {
//        // 1. 建立 TCP 连接（新连接，不复用明文连接）
//        java.net.Socket socket = new java.net.Socket(peerIp, peerPort);
//
//        // 2. DH 密钥交换
//        BigInteger[] localDH = generateDHKeyPair();
//        BigInteger localPrivate = localDH[0];
//        BigInteger localPublic = localDH[1];
//
//        // 3. 发送本地公钥 + 随机填充（主动方先发送）
//        byte[] publicKeyBytes = localPublic.toByteArray();
//        byte[] padding = new byte[PADDING_LENGTH];
//        random.nextBytes(padding);
//        socket.getOutputStream().write(publicKeyBytes);
//        socket.getOutputStream().write(padding);
//
//        // 4. 接收对方公钥 + 填充
//        byte[] peerPublicKeyBytes = new byte[128]; // DH 公钥固定 128 字节
//        socket.getInputStream().read(peerPublicKeyBytes);
//        BigInteger peerPublic = new BigInteger(peerPublicKeyBytes);
//        // 跳过对方填充（无需处理）
//        socket.getInputStream().skip(PADDING_LENGTH);
//
//        // 5. 计算共享密钥 S
//        byte[] sharedSecret = calculateSharedSecret(peerPublic, localPrivate);
//
//        // 6. 发送加密验证包
//        byte[] authPacket = generateAuthPacket(sharedSecret);
//        socket.getOutputStream().write(authPacket);
//
//        // 7. 验证对方响应（简化版，实际需校验哈希）
//        byte[] peerResponse = new byte[1];
//        socket.getInputStream().read(peerResponse);
//        if (peerResponse[0] != 0x00) {
//            throw new Exception("MSE/PE 加密协商失败");
//        }
//
//        // 8. 初始化 RC4 加密/解密器
//        SecretKeySpec rc4Key = deriveRC4Key(sharedSecret);
//        Cipher encryptor = initRC4(rc4Key, true); // 发送数据加密
//        Cipher decryptor = initRC4(rc4Key, false); // 接收数据解密
//
//        // 9. 加密通道内发送 BT 基础握手（核心：所有数据需加密）
//        byte[] btHandshake = buildBTHandshake(); // 构建标准 BT 基础握手
//        byte[] encryptedHandshake = encryptor.update(btHandshake);
//        socket.getOutputStream().write(encryptedHandshake);
//
//        // 10. 后续交互：所有 BT 消息（扩展握手/metadata 请求）都通过 encryptor/decryptor 加密/解密
//        // ...
//    }
//
//    // 构建标准 BT 基础握手（示例）
//    private byte[] buildBTHandshake() {
//        byte[] protocol = "BitTorrent protocol".getBytes();
//        byte[] reserved = new byte[8]; // 扩展协议位需置位（BEP 10）
//        reserved[5] = (byte) 0x10; // 扩展协议位（bit 20）
//        byte[] peerId = "MY_PEER_ID_123456".getBytes(); // 本地 peer_id
//        byte[] handshake = new byte[1 + 19 + 8 + 20 + 20];
//        handshake[0] = 19; // 协议长度
//        System.arraycopy(protocol, 0, handshake, 1, 19);
//        System.arraycopy(reserved, 0, handshake, 20, 8);
//        System.arraycopy(infoHash, 0, handshake, 28, 20);
//        System.arraycopy(peerId, 0, handshake, 48, 20);
//        return handshake;
//    }
}
