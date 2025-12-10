package com.torrent4j.dht;

import com.torrent4j.dht.config.DHTConfig;
import com.torrent4j.dht.model.DhtNode;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.utils.DhtMessage;
import com.torrent4j.kad.NodeId;
import com.torrent4j.kad.RoutingTable;
import com.torrent4j.manager.Task;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.utils.BencodingParser;
import com.torrent4j.utils.ByteUtils;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Consumer;

import static com.torrent4j.dht.contants.DHTConstants.DHT_NODES;

@Slf4j
public class DHTManager {
    /**
     * 本机nodeId
     */
    private final NodeId localId = NodeId.random();
    /**
     * 路由表
     */
    private final RoutingTable<DhtNode> routingTable = new RoutingTable<>(localId, 20);

    //peer 列表
    private final ConcurrentHashMap<String, Map<String, Peer>> infoHash2Ip2PeersMap = new ConcurrentHashMap<>();


    // bootstrap dht node


    private DatagramSocket socket;
    private final Map<String, String> pendingQueries = new HashMap<>();
    private volatile boolean running = true;
    /**
     * 接受数据线程池
     */
    private final ExecutorService receiveThreadPool;
    /**
     * 发送线程池
     */
    private final ExecutorService sendThreadPool;


    private final int port;

    private final DHTReceiverHandler dhtReceiverHandler;
    /**
     * 任务管理器
     */
    private final TaskManager taskManager;
    /**
     * 查找到的peer
     */
    private final Map<String, LinkedBlockingQueue<Peer>> searchedPeers = new ConcurrentHashMap<>();

    public DHTManager(int port, TaskManager taskManager) {
        this.port = port;
        this.taskManager = taskManager;
        this.receiveThreadPool = Executors.newFixedThreadPool(4);
        this.sendThreadPool = Executors.newFixedThreadPool(4);
        this.dhtReceiverHandler = new DHTReceiverHandler(this);
    }

    public LinkedBlockingQueue<Peer> getFilePeersQueue(String fileInfoHash) {
        return searchedPeers.computeIfAbsent(fileInfoHash, k -> new LinkedBlockingQueue<>());
    }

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

    public void start() {
        // 启动DHT
        try {
            // 创建UDP socket，绑定随机端口
            this.socket = new DatagramSocket();
            this.socket.setSoTimeout(port); // 5秒超时
            // 接收线程
            new Thread(this::receiveLoop, "DHT-Receiver").start();
            log.info("DHT服务器启动，端口: {}", port);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        //建立路由表
        //查找自身，初步建立路由表
        this.startFindNode(getNodeId());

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
     *
     * <br>
     * 参考资料<br>
     * https://www.bittorrent.org/beps/bep_0005.html
     *
     * @param infoHashHex 种子infohash的16进制字符串
     * @return
     */
    public void queryPeers(String infoHashHex) {

        NodeId target = new NodeId(ByteUtils.hex2Bytes(infoHashHex));
        //已查询过的node
        List<String> alreadyQueryNode = new ArrayList<>();
        List<DhtNode> closestNodes = this.routingTable.findClosestNodes(target, 5);

        for (DhtNode closestNode : closestNodes) {
            try {
                Map<String, Object> query = DhtMessage.buildGetPeersQuery("aa", closestNode.getNodeId().getId(),target.getId());
                byte[] data = BencodingParser.encode(query);
                InetAddress address = InetAddress.getByName(closestNode.getIp());
                DatagramPacket packet = new DatagramPacket(data, data.length, address, closestNode.getPort());
                this.socket.send(packet);
            } catch (Exception e) {
                log.error("error is {}", e.getMessage());
            }

        }
    }





    private void receiveLoop() {
        byte[] buffer = new byte[1500];

        while (running) {
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);

            try {
                socket.receive(packet);
                // 提交到线程池处理（避免阻塞接收）
                receiveThreadPool.submit(() -> this.dhtReceiverHandler.handlePacket(packet));

            } catch (SocketTimeoutException e) {
                // 正常超时，继续循环
                continue;
            } catch (IOException e) {
                if (running) {
                    System.err.println("接收错误: " + e.getMessage());
                }
            }
        }
    }


    protected void sendResponse(InetSocketAddress target, Map<String, Object> response) {
        try {
            byte[] data = BencodingParser.encode(response);
            DatagramPacket packet = new DatagramPacket(data, data.length, target);
            socket.send(packet);
        } catch (IOException e) {
            System.err.println("发送响应失败: " + e.getMessage());
        }
    }

    /**
     * 停止DHT节点
     */

    public void stop() {
        // 停止DHT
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
        return false;
    }


    public void findNode(DhtNode dhtNode, byte[] targetId) {
        try {
            Map<String, Object> findNodeQuery = DhtMessage.buildFindNodeQuery("aa", targetId, targetId);
            byte[] data = BencodingParser.encode(findNodeQuery);
            InetAddress address = InetAddress.getByName(dhtNode.getIp());
            DatagramPacket packet = new DatagramPacket(data, data.length, address, dhtNode.getPort());
            this.socket.send(packet);
        } catch (Exception e) {
            log.error("error is {}", e.getMessage());
        }

    }


    public void startFindNode(byte[] targetId) {
        Map<String, Object> findNodeQuery = DhtMessage.buildFindNodeQuery("aa", this.getNodeId(), targetId);

        byte[] data = BencodingParser.encode(findNodeQuery);
        log.info("开始查询节点: {}", new String(data));

        for (String node : DHT_NODES) {
            try {
                String[] parts = node.split(":");
                InetAddress address = InetAddress.getByName(parts[0]);
                int port = Integer.parseInt(parts[1]);
                DatagramPacket packet = new DatagramPacket(data, data.length, address, port);
                this.socket.send(packet);
            } catch (Exception e) {
                log.error("error is {}", e.getMessage());
            }
        }


    }


    public void addNode(DhtNode node) {
        this.routingTable.addNode(node);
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

    /**
     * 获取本地存储的数据项数量
     *
     * @return 存储数量
     */

    public int getLocalStorageSize() {
        return 0;
    }

    /**
     * 清理过期的存储数据
     *
     * @return 清理的数量
     */

    public int cleanupStorage() {
        return 0;
    }


    public void updateConfig(DHTConfig config) {

    }


    public DHTConfig getConfig() {
        return null;
    }


    public void setCustomNodeId(String nodeIdHex) {

    }


    /**
     * 异步ping node 是否存活
     */

    public void asyncPing(DhtNode node) {
        sendThreadPool.submit(() -> {
            try {
                Map<String, Object> findNodeQuery = DhtMessage.buildPingQuery("aa", this.getNodeId());

                byte[] data = BencodingParser.encode(findNodeQuery);
                log.info("开始ping节点: {}", new String(data));
                try {
                    InetAddress address = InetAddress.getByName(node.getIp());
                    DatagramPacket packet = new DatagramPacket(data, data.length, address, node.getPort());
                    this.socket.send(packet);
                } catch (Exception e) {
                    log.error("error is {}", e.getMessage());
                }
            } catch (Exception e) {
                log.error("error is {}", e.getMessage());
            }

        });

    }


    public DhtNode getNode(byte[] nodeId) {

        NodeId target = new NodeId(nodeId);
        List<DhtNode> closestNodes = routingTable.findClosestNodes(target, 1);

        if (closestNodes.isEmpty()) {
            return null;
        } else {
            return closestNodes.get(0).getNodeId().equals(target) ? closestNodes.get(0) : null;
        }


    }


    public int getNodeAmount() {
        return routingTable.getNodeAmount();
    }


    public void addPeer(Peer peer) {
        String infoHash = ByteUtils.bytes2HexString(peer.getFileNodeId());
        Task task=taskManager.getTask(infoHash);
        // 注入pieceManager
        peer.setPieceManager(task.getPieceManager());
        // 注入metadataPieceManager
        peer.setMetadataPieceManager(task.getMetadataPieceManager());
        Map<String, Peer> peerMap = infoHash2Ip2PeersMap.computeIfAbsent(infoHash, v -> new HashMap<>());
        // 如果不存在则添加
        peerMap.putIfAbsent(peer.getIp(), peer);
        try {
            getFilePeersQueue(infoHash).put(peer);
        } catch (Exception e) {
            log.error("添加peer失败: {}", e.getMessage());

        }
    }
}
