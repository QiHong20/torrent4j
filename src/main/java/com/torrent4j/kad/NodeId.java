package com.torrent4j.kad;

import com.torrent4j.utils.ByteUtils;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Random;

public class NodeId {
    public final byte[] id;
    public static final int BITS = 160;
//    public static final int K = 20; // K桶大小


    public NodeId(byte[] id) {
        this.id = id;
    }


    public static NodeId random() {
        byte[] bytes = new byte[20]; // 160位 = 20字节
        new Random().nextBytes(bytes);
        return new NodeId(bytes);
    }

    /**
     * Kademlia距离度量：XOR距离
     * 距离越小表示越接近
     */
    public BigInteger xorDistance(NodeId other) {
        return new BigInteger(1, ByteUtils.xor(id, other.id));
    }

    /**
     * 获取K-Bucket索引（0-159）
     * 索引 = 160 - 距离的位长度
     */
    public int getBucketIndex(NodeId other) {
        BigInteger distance = xorDistance(other);
        if (distance.equals(BigInteger.ZERO)) {
            return BITS - 1; // 自身节点
        }
        return BITS - distance.bitLength();
    }

    /**
     * 判断是否比another更接近target
     */
    public boolean isCloserTo(NodeId target, NodeId another) {
        return this.xorDistance(target).compareTo(another.xorDistance(target)) < 0;
    }

    @Override
    public String toString() {
        return "0x" + ByteUtils.bytesToHexString(id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof NodeId nodeId)) return false;
        return Arrays.equals(id, nodeId.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    public byte[] getId() {
        return id;
    }
}
