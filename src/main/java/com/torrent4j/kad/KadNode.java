package com.torrent4j.kad;

/**
 * Kademlia节点（仅算法表示，无网络地址）
 */
public class KadNode {
    /**
     * 节点ID
     */
    protected final NodeId nodeId;
    /**
     * 最后seen时间
     */
    protected long lastSeen;

    public KadNode(NodeId nodeId) {
        this.nodeId = nodeId;
        this.lastSeen = System.currentTimeMillis();
    }

    public KadNode(byte[] nodeId) {
        if (nodeId == null || nodeId.length != 20) {
            throw new IllegalArgumentException("nodeId必须是20字节");
        }
        this.nodeId = new NodeId(nodeId);
        this.lastSeen = System.currentTimeMillis();
    }

    public void updateSeen() {
        this.lastSeen = System.currentTimeMillis();
    }

    public long getLastSeen() {
        return lastSeen;
    }

    public NodeId getNodeId() {
        return nodeId;
    }

    @Override
    public String toString() {
        return nodeId.toString();
    }
}
