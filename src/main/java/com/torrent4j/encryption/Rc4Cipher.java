package com.torrent4j.encryption;

import com.torrent4j.utils.ByteUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * RC4 流加密（适配 MSE/PE 协议，初始化后丢弃前 1024 字节）
 */
public class Rc4Cipher {
    private final byte[] S = new byte[256]; // 状态数组
    private int i = 0;
    private int j = 0;

    /**
     * 初始化 RC4 密钥流
     *
     * @param key 密钥（20 字节 SHA-1 哈希值）
     */
    public Rc4Cipher(byte[] key) {
        // 初始化状态数组 S
        for (int i = 0; i < 256; i++) {
            S[i] = (byte) i;
        }
        // 密钥调度算法（KSA）
        for (int i = 0, j = 0; i < 256; i++) {
            j = (j + S[i] + key[i % key.length]) & 0xFF;
            swap(S, i, j);
        }
        // 丢弃前 1024 字节（协议强制要求，避免弱安全性）
        for (int k = 0; k < MsePeConstants.RC4_DROP_BYTES; k++) {
            nextByte();
        }
    }

    public static void main(String[] args) throws Exception {
        String a = "123456";
        byte[] bytes = ByteUtils.hex2Bytes(a);
//        byte[] key = ByteUtils.hex2Bytes("1234512345123451234512345123451234512345");
        byte[] key = "1234512345123451234512345123451234512345".getBytes();
        Rc4Cipher rc4Cipher = new Rc4Cipher(key);
        byte[] encrypt = rc4Cipher.encrypt(bytes);
        System.out.println(ByteUtils.bytes2HexString(encrypt));


        // 1. 构建 RC4 密钥（原生 RC4 支持任意长度密钥，适配 MSE/PE 的 20 字节密钥）
        SecretKeySpec secretKey = new SecretKeySpec(key, "RC4");

        // 2. 初始化 RC4 加密器（禁用填充，因为 RC4 是流加密，无需填充）
        Cipher rc4Cipher2 = Cipher.getInstance("RC4"); // 等价于 "RC4/ECB/NoPadding"（ECB 模式对 RC4 无影响）
        rc4Cipher2.init(Cipher.ENCRYPT_MODE, secretKey);

//        // 3. 跳过前 1024 字节：加密 1024 个空字节，丢弃结果（仅推进密钥流）
        byte[] dummyData = new byte[MsePeConstants.RC4_DROP_BYTES]; // 1024 字节
        rc4Cipher2.update(dummyData); // 消耗前 1024 字节密钥流，结果不使用

        byte[] bytes1 = rc4Cipher2.doFinal(bytes);
        System.out.println(ByteUtils.bytes2HexString(bytes1));
    }


    /**
     * 加密/解密字节（异或可逆，加密解密同一方法）
     */
    public byte encrypt(byte b) {
        return (byte) (b ^ nextByte());
    }

    /**
     * 加密/解密字节数组
     */
    public byte[] encrypt(byte[] data) {
        byte[] result = new byte[data.length];
        for (int k = 0; k < data.length; k++) {
            result[k] = encrypt(data[k]);
        }
        return result;
    }

    /**
     * 生成下一个伪随机字节（伪随机生成算法 PRGA）
     */
    private byte nextByte() {
        i = (i + 1) & 0xFF;
        j = (j + S[i]) & 0xFF;
        swap(S, i, j);
        return S[(S[i] + S[j]) & 0xFF];
    }

    /**
     * 交换数组元素
     */
    private void swap(byte[] arr, int i, int j) {
        byte temp = arr[i];
        arr[i] = arr[j];
        arr[j] = temp;
    }
}
