package com.torrent4j.dht;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.torrent4j.dht.config.DHTConfig;
import com.torrent4j.dht.model.DhtNode;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.utils.DhtMessageEncoder;
import com.torrent4j.kad.NodeId;
import com.torrent4j.kad.RoutingTable;
import com.torrent4j.manager.Task;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.socket.DatagramPacket;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static com.torrent4j.dht.contants.DHTConstants.DHT_NODES;

@Slf4j
public class DhtManager {
    /**
     * 本机nodeId
     */
    private final NodeId localId;
    /**
     * 路由表
     */
    @Getter
    private final RoutingTable<DhtNode> routingTable;


    // bootstrap dht node


    private volatile boolean running = true;
    /**
     * 接受数据线程池
     */
    private final ExecutorService receiveThreadPool;
    /**
     * 发送线程池
     */
    private final ExecutorService sendThreadPool;


    /**
     * 任务管理器
     */
    private final TaskManager taskManager;


    @Getter
    private final Cache<String, byte[]> cache = CacheBuilder.newBuilder()
            .maximumSize(10000)
            .expireAfterWrite(10, TimeUnit.MINUTES)
            .build();
    /**
     * 查找到的peer
     */
    private final Map<String, LinkedBlockingQueue<Peer>> searchedPeers = new ConcurrentHashMap<>();

    public DhtManager(TaskManager taskManager) {
        this(NodeId.random().id, taskManager);
    }

    public DhtManager(byte[] nodeId, TaskManager taskManager) {
        this.taskManager = taskManager;
        this.receiveThreadPool = Executors.newFixedThreadPool(4);
        this.sendThreadPool = Executors.newFixedThreadPool(4);
        this.localId = new NodeId(nodeId);
        this.routingTable = new RoutingTable<>(localId, 20);
    }

    public LinkedBlockingQueue<Peer> getFilePeersQueue(String fileInfoHash) {
        return searchedPeers.computeIfAbsent(fileInfoHash.toUpperCase(), k -> new LinkedBlockingQueue<>());
    }

    /**
     * <pre>
     * 启动DHT节点
     *  开始建立路由表(find_node)
     *   获取的node加入路由表 => 异步调用ping =>  收到响应后继续find_node
     * </pre>
     * <p>
     * <a href="https://www.bittorrent.org/beps/bep_0005.html">参考资料</a>
     */
    public void start() {
        //建立路由表
        //查找自身，初步建立路由表
        sendThreadPool.submit(() -> {
            this.startFindNode(getNodeId());
        });

    }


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
     * <a href="https://www.bittorrent.org/beps/bep_0005.html">参考资料</a>
     *
     * @param infoHashHex 种子infohash的16进制字符串
     */
    public void queryPeers(String infoHashHex) {

        NodeId target = new NodeId(ByteUtils.hex2Bytes(infoHashHex));
        //已查询过的node
        List<String> alreadyQueryNode = new ArrayList<>();
        List<DhtNode> closestNodes = this.routingTable.findClosestNodes(target, 10);

        for (DhtNode closestNode : closestNodes) {
            if (!closestNode.canRequest()) {
                continue;
            }
            try {
                byte[] transactionId = DhtMessageEncoder.getTransactionId();
//                byte[] msg = DhtMessageEncode.buildGetPeersQuery(transactionId, closestNode, target);
                byte[] msg = DhtMessageEncoder.buildGetPeersQuery(transactionId, this.getNodeId(), target);
                ByteBuf byteBuf = Unpooled.wrappedBuffer(msg);
                cache.put(ByteUtils.bytes2HexString(transactionId), msg);
                InetSocketAddress address = new InetSocketAddress(closestNode.getIp(), closestNode.getPort());
                log.info("向 {} 发送 get_peers 请求", address);
                closestNode.updateRequestTime();
                taskManager.getUdpServer().getChannel().writeAndFlush(new DatagramPacket(byteBuf, address));

            } catch (Exception e) {
                log.error("queryPeers error is {}", e.getMessage());
            }
        }
    }


    protected void sendResponse(InetSocketAddress target, Map<String, Object> response) {
        try {
            byte[] data = BEncodeParser.encode(response);
            ByteBuf byteBuf = Unpooled.wrappedBuffer(data);
            DatagramPacket packet = new DatagramPacket(byteBuf, target);
            taskManager.getUdpServer().getChannel().writeAndFlush(packet);
        } catch (Exception e) {
            log.error("发送响应失败: " + e.getMessage());
        }
    }

    /**
     * 停止DHT节点
     */

    public void stop() {
        //TODO 停止DHT
    }

    public byte[] getNodeId() {
        return localId.getId();
    }


    /**
     * 宣布自己成为指定资源的peer
     *
     * @param infoHashHex 资源infohash
     * @param port        本地端口
     */

    public void announcePeer(String infoHashHex, int port) {
        //TODO
    }

    /**
     * 存储键值对到DHT网络
     *
     * @param key       键 (16进制字符串)
     * @param value     值 (字符串)
     * @param isMutable 是否可变数据
     * @return 存储成功返回true
     */

    public boolean store(String key, String value, boolean isMutable) {
        //TODO
        return false;
    }


    public void findNode(DhtNode dhtNode, byte[] targetId) {
        try {
            byte[] transactionId = DhtMessageEncoder.getTransactionId();
            byte[] findNodeQuery = DhtMessageEncoder.buildFindNodeQuery(transactionId, this.getNodeId(), targetId);
            cache.put(ByteUtils.bytes2HexString(transactionId), findNodeQuery);
            ByteBuf byteBuf = Unpooled.wrappedBuffer(findNodeQuery);
            DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress(dhtNode.getIp(), dhtNode.getPort()));
            log.info("向 {} 发送 find_node 请求", dhtNode.getAddress());
            dhtNode.updateRequestTime();
            taskManager.getUdpServer().getChannel().writeAndFlush(packet);
        } catch (Exception e) {
            log.error("find node error is {}", e.getMessage());
        }

    }


    public void startFindNode(byte[] targetId) {
        log.info("开始查询节点: {}", ByteUtils.bytes2HexString(targetId));

        byte[] transactionId = DhtMessageEncoder.getTransactionId();

        byte[] findNodeQueryData = DhtMessageEncoder.buildFindNodeQuery(transactionId, this.getNodeId(), targetId);

        cache.put(ByteUtils.bytes2HexString(transactionId), findNodeQueryData);

        ByteBuf byteBuf = Unpooled.wrappedBuffer(findNodeQueryData);
        for (String node : DHT_NODES) {
            try {
                String[] parts = node.split(":");
                String ip = parts[0];
                String port = parts[1];
                DatagramPacket packet = new DatagramPacket(byteBuf.copy(), new InetSocketAddress(ip, Integer.parseInt(port)));
                log.info("发送查询节点请求: {}:{}", ip, port);
                taskManager.getUdpServer().getChannel().writeAndFlush(packet);
                log.info("发送查询节点ping: {}:{}", ip, port);
                this.asyncPing(ip, Integer.parseInt(port));
//                        .addListener(future -> {
//                    if (!future.isSuccess()) {
//                        log.error("startFindNode error is {}");
//                    }
//                    log.info("发送查询节点请求成功: {}", node);
//                });
            } catch (Exception e) {
                log.error("startFindNode error is {}", e.getMessage());
            }
        }
        byteBuf.release();

    }


    public void refreshRoutingTable() {

        //TODO
    }

    /**
     * 获取桶(bucket)信息
     *
     * @param bucketIndex 桶索引
     * @return 桶内节点列表
     */

    public List<DhtNode> getBucketNodes(int bucketIndex) {
        return this.routingTable.getBucketNodes(bucketIndex);
    }

    public void updateConfig(DHTConfig config) {

    }


    public DHTConfig getConfig() {
        return null;
    }


    /**
     * 异步ping node 是否存活
     */

    public void asyncPing(String ip, int port) {
        sendThreadPool.submit(() -> {
            try {
                byte[] transactionId = DhtMessageEncoder.getTransactionId();
                byte[] findNodeQueryData = DhtMessageEncoder.buildPingQuery(transactionId, this.getNodeId());
//                cache.put(ByteUtils.bytes2HexString(transactionId), findNodeQueryData);
                ByteBuf byteBuf = Unpooled.wrappedBuffer(findNodeQueryData);
                log.info("ping node: {}:{}", ip, port);
                try {
                    DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress(ip, port));
                    taskManager.getUdpServer().getChannel().writeAndFlush(packet);
                } catch (Exception e) {
                    log.error("error is {}", e.getMessage());
                }
            } catch (Exception e) {
                log.error("error is {}", e.getMessage());
            }

        });

    }


    public int getNodeAmount() {
        return routingTable.getNodeAmount();
    }


    public void addPeer(Peer peer) {
        String infoHash = ByteUtils.bytes2HexString(peer.getFileNodeId()).toUpperCase();
        Task task = taskManager.getTask(infoHash);
        peer = task.addPeer(peer);
        try {
            this.getFilePeersQueue(infoHash).put(peer);
        } catch (Exception e) {
            log.error("添加peer失败: {}", e.getMessage());

        }
    }

    public DhtNode isContainDhtNode(NodeId nodeId) {
        return this.routingTable.isContainDhtNode(nodeId);
    }
}
