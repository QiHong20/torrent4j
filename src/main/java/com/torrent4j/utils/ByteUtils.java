package com.torrent4j.utils;

import io.netty.buffer.ByteBuf;

import java.util.HexFormat;
import java.util.List;

public class ByteUtils {
    public static byte[] int2Bytes(int value, int byteCount) {
        if (byteCount < 1 || byteCount > 4) {
            throw new IllegalArgumentException("byteCount must be between 1 and 4");
        }
        byte[] bytes = new byte[byteCount];

        // 从最高有效字节（Big-endian 大端序）开始填充
        for (int i = 0; i < byteCount; i++) {
            // 计算右移的位数： (byteCount - 1 - i) * 8
            int shift = (byteCount - 1 - i) * 8;
            bytes[i] = (byte) ((value >> shift) & 0xFF);
        }
        return bytes;
    }

    public static int bytes2Int(byte[] bytes) {
        // 1. 校验输入长度（必须 1-4 字节）
        if (bytes == null || bytes.length < 1 || bytes.length > 4) {
            throw new IllegalArgumentException("字节数组长度必须为 1-4！当前长度：" + (bytes == null ? 0 : bytes.length));
        }

        int result = 0;
        for (int i = 0; i < bytes.length; i++) {
            // 2. 关键：& 0xFF 屏蔽符号扩展，将 byte 转为无符号的 32 位整数
            // 3. 大端序：高位字节左移 (8 * (总长度 - 1 - i)) 位
            result |= (bytes[i] & 0xFF) << (8 * (bytes.length - 1 - i));
        }
        return result;
    }


//    public static int bytes2Int(byte[] bytes) {
//        if (bytes.length == 1) {
//            return (bytes[0]&0xff);
//        } else if (bytes.length == 2) {
//            return ((bytes[0]&0xff) << 8) | (bytes[1]&0xff);
//        }
//        if (bytes.length == 3) {
//            return ((bytes[0]&0xff) << 16) | ((bytes[1]&0xff) << 8) | (bytes[2]&0xff);
//        } else {
//            return ((bytes[0]&0xff )<< 24) | ((bytes[1]&0xff) << 16) | ((bytes[2] &0xff)<< 8) | (bytes[3]&0xff);
//        }
//    }

    public static String bytes2HexString(byte[] bytes) {
        StringBuilder hexString = new StringBuilder();
        for (byte b : bytes) {
            String hex = Integer.toHexString(0xFF & b);
            if (hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }
        return hexString.toString();
    }

    public static byte[] hex2Bytes(String infoHashHex) {
        HexFormat hexFormat = HexFormat.of();
        return hexFormat.parseHex(infoHashHex);
    }




    public static byte[] copyByteBuf2Bytes(ByteBuf buf) {
        byte[] bytes = new byte[buf.readableBytes()];
        ByteBuf copy = buf.copy();
        copy.readBytes(bytes);
        copy.release();
        return bytes;
    }

    public static byte[] byteBuf2Bytes(ByteBuf buf) {
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        buf.release();
        return bytes;
    }

    /**
     * 字节数组异或运算
     */
    public static byte[] xor(byte[] a, byte[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException("XOR operands must have the same length");
        }
        byte[] result = new byte[a.length];
        for (int i = 0; i < a.length; i++) {
            result[i] = (byte) (a[i] ^ b[i]);
        }
        return result;
    }

    public static byte[] concat(byte[] bytes, byte[] reset) {
        byte[] result = new byte[bytes.length + reset.length];
        System.arraycopy(bytes, 0, result, 0, bytes.length);
        System.arraycopy(reset, 0, result, bytes.length, reset.length);
        return result;
    }

    public static byte[] concat(List<byte[]> bytesList) {

        int totalLength = bytesList.stream().mapToInt(bytes -> bytes.length).sum();
        byte[] result = new byte[totalLength];
        int offset = 0;
        for (byte[] bytes : bytesList) {
            System.arraycopy(bytes, 0, result, offset, bytes.length);
            offset += bytes.length;
        }
        return result;
    }

    public static byte[] concatByteList(List<Byte> byteList) {

        byte[] result = new byte[byteList.size()];

        for (int i = 0; i < byteList.size(); i++) {
            result[i] = byteList.get(i);
        }
        return result;
    }
}
