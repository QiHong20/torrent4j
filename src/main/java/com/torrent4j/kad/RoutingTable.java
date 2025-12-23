package com.torrent4j.kad;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Kademlia路由表（算法核心）
 * TODO 桶分裂
 */
public class RoutingTable<T extends KadNode> {
    private final NodeId localNodeId;
    private final KBucket<T>[] buckets;
    // K值
    private final int k;

    private final AtomicInteger nodeCount = new AtomicInteger(0);

    public int getNodeAmount() {
        return nodeCount.get();
    }

    /**
     *
     * @param localNodeId 本地节点ID
     * @param k           k桶大小
     */
    public RoutingTable(NodeId localNodeId, int k) {
        this.localNodeId = localNodeId;
        this.k = k;
        this.buckets = new KBucket[NodeId.BITS];

        for (int i = 0; i < NodeId.BITS; i++) {
            buckets[i] = new KBucket<>(i, k);
        }
    }

    /**
     * 添加节点到路由表
     */
    public boolean addNode(T node) {


        // 不添加自身
        //TODO node==null的情况
        if (node.getNodeId().equals(localNodeId)) {
            return false;
        }

        int bucketIndex = localNodeId.getBucketIndex(node.getNodeId());
        if (buckets[bucketIndex].addNode(node)) {
            nodeCount.incrementAndGet();
            return true;
        }
        return false;
    }

    /**
     * 移除节点
     */
    public boolean removeNode(NodeId nodeId) {
        int bucketIndex = localNodeId.getBucketIndex(nodeId);
        boolean b = buckets[bucketIndex].removeNode(nodeId);
        if (b) {
            nodeCount.decrementAndGet();
        }
        return b;
    }


    /**
     * 查找离目标最近的k个节点（Kademlia核心查找算法）
     */
    public List<T> findClosestNodes(NodeId target, int count) {
        List<T> allNodes = new ArrayList<>();
        // 收集所有节点
        for (KBucket<T> bucket : buckets) {
            allNodes.addAll(bucket.getNodes());
        }
        // 按与目标的XOR距离排序
        allNodes.sort(Comparator.comparing(
                node -> node.getNodeId().xorDistance(target)
        ));
        // 返回最近的count个节点
        return allNodes.subList(0, Math.min(count, allNodes.size()));
    }

    public T isContainDhtNode(NodeId nodeId) {
        List<T> closestNodes = findClosestNodes(nodeId, 1);
        if (closestNodes.isEmpty()) {
            return null;
        }
        return Arrays.equals(closestNodes.get(0).nodeId.id, nodeId.id) ? closestNodes.get(0) : null;
    }


    /**
     * 获取指定桶的节点
     */
    public List<T> getBucketNodes(int bucketIndex) {
        if (bucketIndex < 0 || bucketIndex >= NodeId.BITS) {
            return Collections.emptyList();
        }
        return buckets[bucketIndex].getNodes();
    }

    /**
     * 获取路由表统计信息
     */
    public Map<String, Object> getStats() {
        Map<String, Object> stats = new HashMap<>();
        int totalNodes = 0;
        int nonEmptyBuckets = 0;

        for (int i = 0; i < buckets.length; i++) {
            int size = buckets[i].size();
            totalNodes += size;
            if (size > 0) {
                nonEmptyBuckets++;
            }
        }

        stats.put("totalNodes", totalNodes);
        stats.put("nonEmptyBuckets", nonEmptyBuckets);
        stats.put("localNodeId", localNodeId.toString());

        return stats;
    }

    public NodeId getLocalNodeId() {
        return localNodeId;
    }

    public List<T> getAllNode() {
        List<T> allNodes = new ArrayList<>();
        for (KBucket<T> bucket : buckets) {
            allNodes.addAll(bucket.getNodes());
        }
        return allNodes;
    }
}
