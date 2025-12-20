package com.torrent4j.encryption;

import com.torrent4j.utils.BigIntegers;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.apache.commons.codec.digest.DigestUtils;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * MSE/PE 协议核心常量与工具方法
 */
public class MsePeConstants {
    // 协议强制规定的大质数 P（768 位，十六进制转 BigInteger）
    public static final BigInteger P = new BigInteger(
            "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD129024E088A67CC74020BBEA63B139B22514A08798E3404DDEF9519B3CD3A431B302B0A6DF25F14374FE1356D6D51C245E485B576625E7EC6F44C42E9A63A36210000000000090563",
            16
    );
    // 原根 G = 2
    public static final BigInteger G = BigInteger.valueOf(2);
    // 私钥长度（160 位，推荐值）
    public static final int PRIVATE_KEY_BIT_LENGTH = 160;
    // RC4 密钥流初始化后丢弃的字节数
    public static final int RC4_DROP_BYTES = 1024;
    // 握手超时时间（30 秒，协议规定）
    public static final int HANDSHAKE_TIMEOUT_MS = 30000;
    // 填充数据最大长度（512 字节）
    public static final int MAX_PAD_LENGTH = 512;
    // 验证常量 VC（8 字节全 0）
    public static final byte[] VC = new byte[8];

    // 加密模式标识
    public static final int CRYPTO_PLAINTEXT = 0x01; // 明文模式（bit 0）
    public static final int CRYPTO_RC4 = 0x02;       // RC4 加密模式（bit 1）

    // 密钥派生用固定字符串
    private static final byte[] KEY_A = "keyA".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] KEY_B = "keyB".getBytes(StandardCharsets.US_ASCII);
    public static final byte[] REQ1 = "req1".getBytes(StandardCharsets.US_ASCII);
    public static final byte[] REQ2 = "req2".getBytes(StandardCharsets.US_ASCII);
    public static final byte[] REQ3 = "req3".getBytes(StandardCharsets.US_ASCII);

    // 安全随机数生成器（用于生成私钥和填充数据）
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * SHA-1 哈希计算（返回 20 字节）
     */
    public static byte[] sha1(byte[]... inputs) {
        ByteBuf buf = Unpooled.buffer();
        for (byte[] input : inputs) {
            buf.writeBytes(input);
        }
//        byte[] result = DigestUtils.sha1(buf.array());


        byte[] result = DigestUtils.sha1(ByteUtils.byteBuf2Bytes(buf));
        buf.release();
        return result;
    }

    /**
     * 生成随机私钥（160 位）
     */
    public static BigInteger generatePrivateKey() {
        return new BigInteger(PRIVATE_KEY_BIT_LENGTH, SECURE_RANDOM);
    }

    /**
     * 计算 Diffie-Hellman 公钥（Ya = G^Xa mod P）
     */
    public static byte[] generatePublicKey(BigInteger privateKey) {
        BigInteger publicKey = G.modPow(privateKey, P);
        // 公钥转 96 字节大端字节串（不足补 0）
//        return toFixedLengthBytes(publicKey, 96);
        return BigIntegers.encodeUnsigned(publicKey, 96);
    }

    /**
     * 计算 Diffie-Hellman 共享密钥 S（S = Yb^Xa mod P）
     */
    public static BigInteger calculateSharedSecret(BigInteger Xa, byte[] publicKeyBytes) {
        BigInteger Yb = new BigInteger(1, publicKeyBytes);
        return Yb.modPow(Xa, P);
    }

    /**
     * 派生 RC4 密钥（HASH("keyA/B" + S + SKEY)）
     */
    public static byte[] deriveRc4Key(boolean isClientToServer, byte[] sharedSecretBytes, byte[] skey) {
        byte[] keyPrefix = isClientToServer ? KEY_A : KEY_B;
        return sha1(keyPrefix, sharedSecretBytes, skey);
    }

    /**
     * 生成随机填充数据（0~MAX_PAD_LENGTH 字节，全 0 填充）
     */
    public static byte[] generatePadData() {
        int length = SECURE_RANDOM.nextInt(MAX_PAD_LENGTH + 1); // 0~512
        byte[] pad = new byte[length];
        SECURE_RANDOM.nextBytes(pad);
        return pad;
    }
//
//    /**
//     * 将 BigInteger 转为固定长度的大端字节串（不足补前导 0）
//     */
//    public static byte[] toFixedLengthBytes(BigInteger value, int length) {
//        byte[] bytes = value.toByteArray();
//        if (bytes.length == length) {
//            return bytes;
//        }
//        // 不足长度补前导 0
//        ByteBuf buf = Unpooled.buffer(length);
//        if (bytes.length < length) {
//            buf.writeZero(length - bytes.length);
//            buf.writeBytes(bytes);
//        } else {
//            // 超过长度截取后 length 字节（理论上不会发生，因 P 是 768 位）
//            buf.writeBytes(bytes, bytes.length - length, length);
//        }
//        byte[] result = buf.array();
//        buf.release();
//        return result;
//    }
}
