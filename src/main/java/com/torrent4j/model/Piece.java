package com.torrent4j.model;

import java.util.Arrays;
import java.util.BitSet;

public class Piece {
    private final int index;
    private final byte[] data;
    private final BitSet receivedBlocks;

    public Piece(int index, int length) {
        this.index = index;
        this.data = new byte[length];
        this.receivedBlocks = new BitSet();
    }

    public void storeBlock(int begin, byte[] blockData) {
        System.arraycopy(blockData, 0, data, begin, blockData.length);
        receivedBlocks.set(begin / (16 * 1024)); // 标记16KB块为已接收
    }

    public boolean isComplete() {
        // 检查是否所有块都已接收
        return receivedBlocks.cardinality() == (data.length + 16 * 1024 - 1) / (16 * 1024);
    }

    public boolean verifyHash(byte[] expectedHash) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-1");
            byte[] actualHash = digest.digest(data);
            return Arrays.equals(expectedHash, actualHash);
        } catch (Exception e) {
            return false;
        }
    }
}
