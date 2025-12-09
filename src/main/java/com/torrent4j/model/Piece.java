package com.torrent4j.model;

import lombok.Getter;
import lombok.Setter;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * piece对象
 *
 */
public class Piece {
    /**
     * piece索引
     */
    @Getter
    private final int index;
    /**
     * piece 数据
     */
    @Getter
    private byte[] data;

    /**
     * 优先级
     */
    @Getter
    @Setter
    private int priority = 5;
    /**
     * 已接收的block
     */
    private final BitSet receivedBlocks;

    /**
     * block 已经请求的map
     */
    private final Map<Integer, Integer> blockRequestedMap = new ConcurrentHashMap<>();

    /**
     * 获取一个下载的块索引
     */
    public synchronized Integer getNextDownloadBlockIndex() {
        if (this.isComplete()) {
            return null;
        }

        for (int i = 0; i < getBlockAmount(data.length); i++) {
            if (receivedBlocks.get(i)) {
                continue;
            }
            if (!blockRequestedMap.containsKey(i)) {
                blockRequestedMap.put(i, 0);
                return i;
            }
        }
        return null;
    }
    public synchronized  void setBlockRequesting(Integer blockIndex) {
        if (!blockRequestedMap.containsKey(blockIndex)) {
            blockRequestedMap.put(blockIndex, 0);
        }else{
            blockRequestedMap.put(blockIndex, blockRequestedMap.get(blockIndex) + 1);
        }
    }

//    /**
//     * 二次尝试，
//     */
//    public synchronized Integer getNextDownloadBlockIndexRetry() {
//        if (this.isComplete()) {
//            return null;
//        }
//        //未找到没有的则从blockRequestedMap 中获取最小获取次数的块索引
//        Integer key = Collections.min(blockRequestedMap.entrySet(), Comparator.comparingInt(Map.Entry::getValue)).getKey();
//        blockRequestedMap.put(key, blockRequestedMap.get(key) + 1);
//        return key;
//    }

    /**
     * 返回完成度
     */
    public double getCompletedRate() {
        return receivedBlocks.cardinality() * 1.0 / getBlockAmount(data.length);
    }

    public Piece(int index, int length) {
        this.index = index;
        this.data = new byte[length];
        this.receivedBlocks = new BitSet(getBlockAmount(length));
    }

    /**
     * 存储块数据
     *
     * @param offset    偏移量
     * @param blockData 块数据
     */
    public synchronized void storeBlock(int offset, byte[] blockData) {
        System.arraycopy(blockData, 0, data, offset, blockData.length);
        // 标记16KB块为已接收
        receivedBlocks.set(offset / (16 * 1024));
        // 移除已接收的块的请求记录
        blockRequestedMap.remove(offset / (16 * 1024));

    }

    public int getBlockAmount(int pieceLength) {
        return (pieceLength) / (16 * 1024) + (pieceLength % (16 * 1024) == 0 ? 0 : 1);
    }

    public boolean isComplete() {
        // 检查是否所有块都已接收
        return receivedBlocks.cardinality() == (data.length + 16 * 1024 - 1) / (16 * 1024);
    }

    /**
     * 验证piece的hash
     */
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
