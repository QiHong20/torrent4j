package com.torrent4j.dht.inter;

import com.torrent4j.dht.config.DHTConfig;
import com.torrent4j.dht.model.DhtNode;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.kad.NodeId;

import java.util.List;

public interface DHTManagerInterface {

    // ==================== 节点管理 ====================

    void addInfoHash(String infoHash);

    void removeInfoHash(String infoHash);

    /**
     * <pre>
     * 启动DHT节点
     *  开始建立路由表(find_node)
     *   获取的node加入路由表 => 异步调用ping =>  收到响应后继续find_node
     *
     * </pre>
     * <p>
     * 参考资料<br>
     * https://www.bittorrent.org/beps/bep_0005.html
     */
    void start();

    /**
     * 停止DHT节点
     */
    void stop();


// TODO   /**
//     * 获取节点状态信息
//     * @return 状态映射表
//     */
//    Map<String, Object> getStatus();


    // ==================== 核心DHT操作 ====================

    /**
     * 查询指定infohash的peer列表
     * <pre>
     *  首先本地路由表中查找最接近的count个节点
     *   对每个节点直接调用get_peers
     *    获取的node则加入路由表
     *      每个节点直接调用get_peers(重复执行
     *      异步调用ping
     *    获取的peer则加入peer列表（infoHash 的一个peer桶）
     *     尝试连接每个peer
     * </pre>
     *
     * <br>
     * 参考资料<br>
     * https://www.bittorrent.org/beps/bep_0005.html
     *
     * @param infoHashHex 种子infohash的16进制字符串
     * @return
     */
    void queryPeers(String infoHashHex, int count);


//    /**
//     * 异步查询peer列表
//     * @param infoHashHex infohash
//     * @param callback 查询结果回调
//     */
//    void queryPeersAsync(String infoHashHex, DHTCallback<Set<Peers>> callback);


    void queryPeers(DhtNode node, NodeId nodeId);

    /**
     * 宣布自己成为指定资源的peer
     *
     * @param infoHashHex 资源infohash
     * @param port        本地端口
     */
    void announcePeer(String infoHashHex, int port);

    /**
     * 存储键值对到DHT网络
     *
     * @param key       键 (16进制字符串)
     * @param value     值 (字符串)
     * @param isMutable 是否可变数据
     * @return 存储成功返回true
     */
    boolean store(String key, String value, boolean isMutable);

    void findNode(DhtNode dhtNode, byte[] targetId);

    /**
     * 开始查找最近的节点
     */
    void startFindNode(byte[] targetId);

    // ==================== 路由表管理 ====================
//TODO
//    /**
//     * 获取路由表统计信息
//     * @return 统计信息
//     */
//    RoutingTableStats getRoutingTableStats();


    /**
     * 手动添加节点到路由表
     *
     */
    void addNode(DhtNode node);

    /**
     * 刷新路由表
     */
    void refreshRoutingTable();

    /**
     * 获取桶(bucket)信息
     *
     * @param bucketIndex 桶索引
     * @return 桶内节点列表
     */
    List<DhtNode> getBucketNodes(int bucketIndex);


    // ==================== 数据管理 ====================

    /**
     * 获取本地存储的数据项数量
     *
     * @return 存储数量
     */
    int getLocalStorageSize();

    /**
     * 清理过期的存储数据
     *
     * @return 清理的数量
     */
    int cleanupStorage();

//TODO    /**
//     * 导出本地存储的数据
//     * @return 数据映射表
//     */
//    Map<String, StoredValue> exportStorage();

// TODO   /**
//     * 导入存储数据
//     * @param data 数据映射表
//     */
//    void importStorage(Map<String, StoredValue> data);


    // ==================== 网络统计 ====================

//TODO    /**
//     * 获取网络统计信息
//     * @return 统计信息
//     */
//    NetworkStats getNetworkStats();

// TODO   /**
//     * 重置统计信息
//     */
//    void resetStats();

// TODO   /**
//     * 获取最近的操作日志
//     * @param limit 最多返回条数
//     * @return 操作日志列表
//     */
//    List<OperationLog> getRecentLogs(int limit);


    // ==================== 配置管理 ====================

    /**
     * 更新配置
     *
     * @param config 配置对象
     */
    void updateConfig(DHTConfig config);

    /**
     * 获取当前配置
     *
     * @return 配置对象
     */
    DHTConfig getConfig();

    /**
     * 设置自定义节点ID（主要用于测试）
     *
     * @param nodeIdHex 节点ID
     */
    void setCustomNodeId(String nodeIdHex);

    void asyncPing(DhtNode node);

    DhtNode getNode(byte[] nodeId);

    int getNodeAmount();

    /**
     * 添加peer
     * @param peer 传输节点
     */
    void addPeer(Peer peer);
}
