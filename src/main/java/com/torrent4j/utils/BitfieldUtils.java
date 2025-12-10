package com.torrent4j.utils;

import lombok.extern.slf4j.Slf4j;

import java.util.BitSet;

@Slf4j
public class BitfieldUtils {


    public static BitSet toBitSet(byte[] bitfield, int pieceCount) {
        // 1. 入参合法性校验
        if (pieceCount < 0) {
            throw new IllegalArgumentException("总 Piece 数不能为负数: " + pieceCount);
        }
        if (pieceCount == 0) {
            return new BitSet(0); // 无 Piece 时返回空 BitSet
        }
        if (bitfield == null || bitfield.length == 0) {
            log.warn("Bitfield 字节数组为空，返回空 BitSet（表示无任何 Piece）");
            return new BitSet(pieceCount);
        }
        int index = 0;
        BitSet bitSet = new BitSet(pieceCount);

        for (byte bit : bitfield) {
            if ((bit & 0x80) != 0) {
                bitSet.set(index * 8);
            }
            if ((bit & 0x40) != 0) {
                bitSet.set(index * 8 + 1);
            }
            if ((bit & 0x20) != 0) {
                bitSet.set(index * 8 + 2);
            }
            if ((bit & 0x10) != 0) {
                bitSet.set(index * 8 + 3);
            }
            if ((bit & 0x08) != 0) {
                bitSet.set(index * 8 + 4);
            }
            if ((bit & 0x04) != 0) {
                bitSet.set(index * 8 + 5);
            }
            if ((bit & 0x02) != 0) {
                bitSet.set(index * 8 + 6);
            }
            if ((bit & 0x01) != 0) {
                bitSet.set(index * 8 + 7);
            }


            index++;
        }
        // 6. 日志输出（可选，便于调试）
        log.info("Bitfield 转 BitSet 完成 | 原始字节数={}, 总 Piece 数={}, 拥有 Piece 数={}",
                bitfield.length, pieceCount, bitSet.cardinality());
        return bitSet;
    }

}
