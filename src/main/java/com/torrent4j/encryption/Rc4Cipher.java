package com.torrent4j.encryption;

import java.util.concurrent.atomic.AtomicLong;

/**
 * RC4 流加密（适配 MSE/PE 协议，初始化后丢弃前 1024 字节）
 */
public class Rc4Cipher {
    private final byte[] S = new byte[256]; // 状态数组
    private int i = 0;
    private int j = 0;

    private byte[] initKey;

    private AtomicLong count = new AtomicLong(0);

    /**
     * 初始化 RC4 密钥流
     *
     * @param key 密钥（20 字节 SHA-1 哈希值）
     */
    public Rc4Cipher(byte[] key) {
        this.initKey = key;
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

    public Rc4Cipher copy() {
        return new Rc4Cipher(initKey);
    }

    public void clearInitKye() {
        initKey = null;
    }
    /**
     * 加密/解密字节（异或可逆，加密解密同一方法）
     */
    public byte encrypt(byte b) {
        count.addAndGet(1);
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
