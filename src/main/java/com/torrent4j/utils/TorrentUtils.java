package com.torrent4j.utils;

import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;

public class TorrentUtils {

    public static boolean verify(List<byte[]> metadataBytes, String infoHash) {
        try {
            // 3. 计算 metadata 字节数组的 SHA-1 哈希（核心步骤）
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            for (byte[] bytes : metadataBytes) {
                sha1.update(bytes);
            }
            byte[] actualHash = sha1.digest(); // 计算实际哈希（20 字节二进制）

            // 4. 将 16 进制 info_hash 字符串转为 20 字节二进制数组（目标哈希）
            byte[] targetHash = ByteUtils.hex2Bytes(infoHash);

            // 5. 字节级对比：实际哈希 vs 目标哈希（完全一致才合法）
            return Arrays.equals(actualHash, targetHash);

        } catch (NoSuchAlgorithmException e) {
            // SHA-1 是 JDK 内置算法，理论上不会抛出此异常，兜底处理
            throw new RuntimeException("SHA-1 哈希算法不可用", e);
        }
    }

    public static byte[] getInfoHash(byte[] metadataBytes) {
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            sha1.update(metadataBytes);
            return sha1.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-1 哈希算法不可用", e);
        }
    }


}
