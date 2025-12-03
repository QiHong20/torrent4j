package com.torrent4j.kad;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;

/**
 * K-Bucket实现（算法核心）
 */
public class KBucket<T extends KadNode> {
    private final int index; // 桶索引 0-159
    private final int k;
    private final LinkedList<T> nodes;
    private long lastChanged;

    public KBucket(int index, int k) {
        this.index = index;
        this.k = k;
        this.nodes = new LinkedList<>();
        this.lastChanged = System.currentTimeMillis();
    }

    /**
     * 添加节点到K-Bucket（核心算法）
     * 1. 如果节点已存在，移到尾部（LRU）
     * 2. 如果桶未满，添加到尾部
     * 3. 如果桶已满，ping头部节点决定是否替换
     */
    public synchronized boolean addNode(T node) {
        // 检查是否已存在
        Iterator<T> iterator = nodes.iterator();
        while (iterator.hasNext()) {
            T existing = iterator.next();
            if (existing.getNodeId().equals(node.getNodeId())) {
                // 存在：移到尾部（最近使用）
                iterator.remove();
                nodes.addLast(existing);
                existing.updateSeen();
                lastChanged = System.currentTimeMillis();
                return true;
            }
        }

        // 桶未满，直接添加
//        if (nodes.size() < k) {
            nodes.addLast(node);
            lastChanged = System.currentTimeMillis();
            return true;
//        }

        //TODO 实现桶分裂
        // 大于桶则
        // 桶分裂
        // addNode(node)
//
//        // 桶已满：需要ping最老的节点
//        KadNode oldest = nodes.getFirst();
//
//        // 模拟ping结果（实际实现中这里会发送网络请求）
//        boolean isAlive = pingNode(oldest);
//
//        if (isAlive) {
//            // 节点存活：移到尾部
//            nodes.removeFirst();
//            nodes.addLast(oldest);
//            oldest.updateSeen();
//            return false; // 新节点未加入
//        } else {
//            // 节点失效：移除并添加新节点
//            nodes.removeFirst();
//            nodes.addLast(node);
//            lastChanged = System.currentTimeMillis();
//            return true;
//        }
    }

    /**
     * 模拟ping操作
     * 实际实现中应发送网络请求并等待响应
     */
    private boolean pingNode(KadNode node) {
        //TODO 网络请求
        // 简化：90%概率返回存活
        // 实际应根据网络响应判断
        long timeSinceLastSeen = System.currentTimeMillis() - node.getLastSeen();
        return Math.random() > 0.1 && timeSinceLastSeen < 3600000; // 1小时内活跃
    }

    /**
     * 获取桶内所有节点（按最近使用排序）
     */
    public synchronized List<T> getNodes() {
        return new ArrayList<>(nodes);
    }

    /**
     * 获取桶内节点数量
     */
    public synchronized int size() {
        return nodes.size();
    }

    /**
     * 检查桶是否包含指定节点
     */
    public synchronized boolean contains(NodeId nodeId) {
        return nodes.stream().anyMatch(n -> n.getNodeId().equals(nodeId));
    }

    /**
     * 移除指定节点
     */
    public synchronized boolean removeNode(NodeId nodeId) {
        return nodes.removeIf(n -> n.getNodeId().equals(nodeId));
    }

    /**
     * 获取最老的节点（用于ping检查）
     */
    public synchronized KadNode getOldestNode() {
        return nodes.isEmpty() ? null : nodes.getFirst();
    }

    /**
     * 刷新桶：ping所有节点，移除失效节点
     */
    public synchronized void refresh() {
        Iterator<T> iterator = nodes.iterator();
        while (iterator.hasNext()) {
            KadNode node = iterator.next();
            if (!pingNode(node)) {
                iterator.remove();
            }
        }
    }

    public int getIndex() {
        return index;
    }

    public boolean isFull() {
        return nodes.size() >= k;
    }
}
