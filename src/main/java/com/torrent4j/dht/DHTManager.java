package com.torrent4j.dht;

import com.torrent4j.dht.config.DHTConfig;
import com.torrent4j.dht.inter.DHTManagerInterface;
import com.torrent4j.dht.model.DhtNode;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.utils.DhtMessage;
import com.torrent4j.kad.NodeId;
import com.torrent4j.kad.RoutingTable;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.utils.Bencoding;
import com.torrent4j.utils.ByteUtils;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
public class DHTManager implements DHTManagerInterface {
    //本机nodeId
    private final NodeId localId = NodeId.random();
    //路由表
    private final RoutingTable<DhtNode> routingTable = new RoutingTable<>(localId, 20);

    //需要查找peer的infoHash
    private final ConcurrentHashMap<String, NodeId> needGetPeersInfoHashs = new ConcurrentHashMap<>();
    //peer 列表
    private final ConcurrentHashMap<String, Map<String, Peer>> infoHash2Ip2PeersMap = new ConcurrentHashMap<>();


    // bootstrap dht node
    private static final String[] DHT_NODES = {
            // 1. Transmission项目维护（最稳定）
            "dht.transmissionbt.com:6881",

            // 2. μTorrent维护
            "router.utorrent.com:6881",
            "router.utorrent.com:6991",

            // 3. libtorrent维护
            "dht.libtorrent.org:25401",

            // 4. 其他知名节点
            "dht.aelitis.com:6881",        // Vuze/Azureus
            "router.bittorrent.com:6881",  // 官方BitTorrent
            "dht.btz.me:6881",
            "dht.dler.com:6881",          // 国内优化节点
            "dht.btfan.net:6881",
            "dht.transmissionbt.com:80",
            "dht.libtorrent.org:80",
            // 国际节点
            "dht01.transmissionbt.com:6881",
            "dht02.transmissionbt.com:6881",
            "dht03.transmissionbt.com:6881",
            "dht.anacrolix.link:42069",     // 新出现的节点
            "inferno.demonoid.is:3418",     // Demonoid的DHT

            // 国内友好节点（如果有）
            "dht.chinacache.net:6881",      // 网宿科技
            "dht.btchina.net:6881",         // 已关闭，但部分镜像还在

            // IPv6节点
            "router.silotis.us:6881",       // IPv6支持
            "dht.ipv6.btfan.net:6881"
    };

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
    /**
     * 寻找peers线程池
     */
    private final ExecutorService peerDiscoveryThreadPool;


    private final int port;

    private final DHTReceiverHandler dhtReceiverHandler;
    //任务管理器
    private final TaskManager taskManager;

    public DHTManager(int port, TaskManager taskManager) {
        this.port = port;
        this.taskManager = taskManager;
        this.receiveThreadPool = Executors.newFixedThreadPool(4);
        this.sendThreadPool = Executors.newFixedThreadPool(4);
        this.peerDiscoveryThreadPool = Executors.newFixedThreadPool(1);
        this.dhtReceiverHandler = new DHTReceiverHandler(this);

        peerDiscoveryThreadPool.submit(new Runnable() {
            @Override
            public void run() {
                while (true) {

                    if (!running) {
                        try {
                            Thread.sleep(50);
                        } catch (InterruptedException e) {
                            throw new RuntimeException(e);
                        }
                    }
                    for (String infoHash : needGetPeersInfoHashs.keySet()) {
                        queryPeers(infoHash, 5);
                    }
                    try {
                        Thread.sleep(50);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }
                }
            }
        });
    }

    @Override
    public void addInfoHash(String infoHash) {
        this.needGetPeersInfoHashs.put(infoHash, new NodeId(ByteUtils.hex2Bytes(infoHash)));
    }

    @Override
    public void removeInfoHash(String infoHash) {
        this.needGetPeersInfoHashs.remove(infoHash);
    }

    @Override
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
            byte[] data = Bencoding.encode(response);
            DatagramPacket packet = new DatagramPacket(data, data.length, target);
            socket.send(packet);
        } catch (IOException e) {
            System.err.println("发送响应失败: " + e.getMessage());
        }
    }

    @Override
    public void stop() {
        // 停止DHT
    }

    public byte[] getNodeId() {
        return localId.getId();
    }


    @Override
    public void queryPeers(String infoHashHex, int count) {
        NodeId target = new NodeId(ByteUtils.hex2Bytes(infoHashHex));
        List<DhtNode> closestNodes = this.routingTable.findClosestNodes(target, count);

        for (DhtNode closestNode : closestNodes) {
            this.queryPeers(closestNode, target);
        }
    }

    @Override
    public void queryPeers(DhtNode node, NodeId targetNodeId) {
        try {
            Map<String, Object> query = DhtMessage.buildGetPeersQuery("aa", node.getNodeId().getId(), targetNodeId.getId());
            byte[] data = Bencoding.encode(query);
            InetAddress address = InetAddress.getByName(node.getIp());
            DatagramPacket packet = new DatagramPacket(data, data.length, address, node.getPort());
            this.socket.send(packet);
        } catch (Exception e) {
            log.error("error is {}", e.getMessage());
        }


    }

    @Override
    public void announcePeer(String infoHashHex, int port) {

    }

    @Override
    public boolean store(String key, String value, boolean isMutable) {
        return false;
    }


    @Override
    public void findNode(DhtNode dhtNode, byte[] targetId) {
        try {
            Map<String, Object> findNodeQuery = DhtMessage.buildFindNodeQuery("aa", targetId, targetId);
            byte[] data = Bencoding.encode(findNodeQuery);
            InetAddress address = InetAddress.getByName(dhtNode.getIp());
            DatagramPacket packet = new DatagramPacket(data, data.length, address, dhtNode.getPort());
            this.socket.send(packet);
        } catch (Exception e) {
            log.error("error is {}", e.getMessage());
        }

    }

    @Override
    public void startFindNode(byte[] targetId) {
        Map<String, Object> findNodeQuery = DhtMessage.buildFindNodeQuery("aa", this.getNodeId(), targetId);

        byte[] data = Bencoding.encode(findNodeQuery);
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

    @Override
    public void addNode(DhtNode node) {
        this.routingTable.addNode(node);
    }

    @Override
    public void refreshRoutingTable() {

        //TODO
    }

    @Override
    public List<DhtNode> getBucketNodes(int bucketIndex) {
        return this.routingTable.getBucketNodes(bucketIndex);
    }

    @Override
    public int getLocalStorageSize() {
        return 0;
    }

    @Override
    public int cleanupStorage() {
        return 0;
    }

    @Override
    public void updateConfig(DHTConfig config) {

    }

    @Override
    public DHTConfig getConfig() {
        return null;
    }

    @Override
    public void setCustomNodeId(String nodeIdHex) {

    }


    /**
     * 异步ping node 是否存活
     */
    @Override
    public void asyncPing(DhtNode node) {
        sendThreadPool.submit(() -> {
            try {
                Map<String, Object> findNodeQuery = DhtMessage.buildPingQuery("aa", this.getNodeId());

                byte[] data = Bencoding.encode(findNodeQuery);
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

    @Override
    public DhtNode getNode(byte[] nodeId) {

        NodeId target = new NodeId(nodeId);
        List<DhtNode> closestNodes = routingTable.findClosestNodes(target, 1);

        if (closestNodes.isEmpty()) {
            return null;
        } else {
            return closestNodes.get(0).getNodeId().equals(target) ? closestNodes.get(0) : null;
        }


    }

    @Override
    public int getNodeAmount() {
        return routingTable.getNodeAmount();
    }


    @Override
    public void addPeer(Peer peer) {
        // 注入pieceManager
        peer.setPieceManager(taskManager.getPieceManager(ByteUtils.bytesToHexString(peer.getFileNodeId())));
        // 注入metadataPieceManager
        peer.setMetadataPieceManager(taskManager.getMetadataPieceManager(ByteUtils.bytesToHexString(peer.getFileNodeId())));
        Map<String, Peer> peerMap = infoHash2Ip2PeersMap.computeIfAbsent(ByteUtils.bytesToHexString(peer.getFileNodeId()), v -> new HashMap<>());
        // 如果不存在则添加
        peerMap.putIfAbsent(peer.getIp(), peer);
    }
}
