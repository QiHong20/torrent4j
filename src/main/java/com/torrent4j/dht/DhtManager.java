package com.torrent4j.dht;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.torrent4j.dht.announce.DhtAnnounceManager;
import com.torrent4j.dht.model.DhtNode;
import com.torrent4j.dht.utils.DhtMessageEncoder;
import com.torrent4j.kad.NodeId;
import com.torrent4j.kad.RoutingTable;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.event.DhtFindNodeEvent;
import com.torrent4j.manager.event.DhtGetPeerEvent;
import com.torrent4j.manager.event.DhtNodeInvalidEvent;
import com.torrent4j.model.PendingPeer;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import com.torrent4j.utils.TorrentUtils;
import com.torrent4j.utils.bencode.ArrayBEncodeElement;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import com.torrent4j.utils.bencode.StringBEncodeElement;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.socket.DatagramPacket;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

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


    @Getter
    private volatile boolean running = false;

    /**
     * 发送线程池
     */
    private final ExecutorService sendThreadPool = Executors.newFixedThreadPool(4);

    /**
     * 存储线程池
     */
    private final ExecutorService storeThreadPool = Executors.newSingleThreadExecutor();
    /**
     * 检查node线程池
     */
    private final ExecutorService checkNodeThreadPool = Executors.newSingleThreadExecutor();


    /**
     * 任务管理器
     */
    private final TaskManager taskManager;
    /**
     * 检查node时间
     */
    private final static long CHECK_NODE_INTERVAL = 5 * 1000;

    /**
     * node节点检测时间
     */
    private final static long NODE_CHECK_TIME = 10 * 60 * 1000;
    /**
     * node节点死亡时间
     */
    private final static long NODE_DEAD_TIME = 12 * 60 * 1000;


    @Getter
    private final Cache<String, byte[]> cache = CacheBuilder.newBuilder().maximumSize(10000).expireAfterWrite(10, TimeUnit.MINUTES).build();
    /**
     * 查找到的peer
     */
    private final Map<String, LinkedBlockingQueue<PendingPeer>> searchedPeers = new ConcurrentHashMap<>();

    /**
     * 宣告管理器
     */
    private final DhtAnnounceManager dhtAnnounceManager = new DhtAnnounceManager();

    private final AtomicBoolean shutdown = new AtomicBoolean(false);

    public DhtManager(TaskManager taskManager) {
//        this(NodeId.random().id, taskManager);
//        this(NodeId.random().id, taskManager);

        this(TorrentUtils.randomId(), taskManager);
    }

    public List<DhtAnnounceManager.AnnounceDht> getAnnounceDhtList(byte[] infoHash) {

        return dhtAnnounceManager.getInfoHashAnnounceDhtList(infoHash);
    }

    public DhtManager(byte[] nodeId, TaskManager taskManager) {
        this.taskManager = taskManager;
        this.localId = new NodeId(nodeId);
        this.routingTable = new RoutingTable<>(localId, 20);

        storeThreadPool.submit(() -> {
            while (true) {
                Thread.sleep(30 * 1000);
                if (!running) {
                    continue;
                }
                storeDhtNodeCache();
            }
        });
        checkNodeThreadPool.submit(() -> {
            while (true) {
                Thread.sleep(CHECK_NODE_INTERVAL);
                if (!running) {
                    continue;
                }
                checkNodeValid();
            }
        });
    }

    /**
     * 检测node是否活跃
     */
    private void checkNodeValid() {
        routingTable.getAllNode().forEach(node -> {
            // 十分钟后未收到pong，则认为该节点已失效
            long l = System.currentTimeMillis() - node.getLastSeen();
            if (l > NODE_DEAD_TIME) {
                if (taskManager.printDhtLog()) {
                    log.debug("[DHT]节点 {} 已失效", node.getNodeId());
                    taskManager.emitEvent(new DhtNodeInvalidEvent(node.getNodeId().getId(), node.getIp(), node.getPort()));
                }
                routingTable.removeNode(node.getNodeId());
            } else if (l > NODE_CHECK_TIME) {
                this.asyncPing(node.getIp(), node.getPort());
            }
        });

    }

    public LinkedBlockingQueue<PendingPeer> getFilePeersQueue(String fileInfoHash) {
        return searchedPeers.computeIfAbsent(fileInfoHash.toLowerCase(), k -> new LinkedBlockingQueue<>());
    }

    /**
     * <pre>
     * 启动DHT节点
     *  1. 加载本地缓存路由表（若存在），并验证节点活性
     *  2. 若无本地节点或有效节点过少，连接 bootstrap 节点
     *  3. 发起 find_node（目标为自身 Node ID），递归扩展路由表
     * </pre>
     * <p>
     * <a href="https://www.bittorrent.org/beps/bep_0005.html">参考资料</a>
     */
    public void start() {
        if (running) {
//            log.warn("DHT 节点已启动，无需重复调用");
            return;
        }
        running = true;
        // 步骤 1：加载本地路由表（核心优化1：加载后必须验证活性）
        List<DhtNode> localDhtNode = this.loadLocalDhtNode();
        localDhtNode.forEach(node -> {
            // 异步ping ，接收到pong后自动加入路由表
            asyncPing(node.getIp(), node.getPort());
        });

        if (localDhtNode.isEmpty()) {
            //建立路由表
            sendThreadPool.submit(() -> {
                this.startFindNode(getNodeId());
            });
        }
    }

    private List<DhtNode> loadLocalDhtNode() {
        try {
            File dhtRouteTableCache = taskManager.getDhtRouteTableCache();

            if (dhtRouteTableCache.exists()) {
                try (FileInputStream fis = new FileInputStream(dhtRouteTableCache)) {

                    byte[] bytes = fis.readAllBytes();
                    BEncodeElement decode = BEncodeParser.decode(bytes);
                    if (decode instanceof DictBEncodeElement dictBEncodeElement) {
                        byte[] ids = BEncodeParser.getBytes(dictBEncodeElement, "id");
                        NodeId nodeId = new NodeId(ids);
                        byte[] nodes = BEncodeParser.getBytes(dictBEncodeElement, "nodes");
                        this.onFoundNodes(nodes);
                        byte[] nodes6 = BEncodeParser.getBytes(dictBEncodeElement, "nodes6");
                        this.onFoundNodes6(nodes6);
                    }

                }

                return new ArrayList<>();
            } else {
                return new ArrayList<>();
            }
        } catch (Exception e) {
            log.error("[DHT]loadLocalDhtNode error", e);
            throw new RuntimeException(e);
        }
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
        if (shutdown.get()) {
            log.warn("DHT 节点已关闭，无需查询");
            return;
        }
        if (!running) {
            log.warn("DHT 节点未启动，无需查询");
            return;
        }

        NodeId target = new NodeId(ByteUtils.hex2Bytes(infoHashHex));
        List<DhtNode> closestNodes = this.routingTable.findClosestNodes(target, 20);

        for (DhtNode closestNode : closestNodes) {
            if (!closestNode.canRequest()) {
                continue;
            }
            try {
                byte[] transactionId = DhtMessageEncoder.getTransactionId();
//                byte[] getPeersQuery = DhtMessageEncode.buildGetPeersQuery(transactionId, closestNode, target);
                byte[] getPeersQuery = DhtMessageEncoder.buildGetPeersQuery(transactionId, this.getNodeId(), ByteUtils.hex2Bytes(infoHashHex));
                ByteBuf byteBuf = Unpooled.wrappedBuffer(getPeersQuery);
                cache.put(ByteUtils.bytes2HexString(transactionId), getPeersQuery);
                InetSocketAddress address = new InetSocketAddress(closestNode.getIp(), closestNode.getPort());
                if (taskManager.printDhtLog()) {

                    log.debug("[DHT]向 {} 发送 get_peers 请求", address);
                }
                closestNode.updateRequestTime();
                taskManager.getUdpServer().getChannel().writeAndFlush(new DatagramPacket(byteBuf, address));

            } catch (Exception e) {
                log.error("[DHT]queryPeers error is {}", e.getMessage());
            }
        }
    }


    /**
     * 停止DHT节点
     */

    public void stop() {
        running = false;
    }

    public byte[] getNodeId() {
        return localId.getId();
    }


    /**
     * 宣布自己成为指定资源的peer
     *
     * @param infoHash 资源infohash
     * @param port     本地端口
     * @param token    token
     */

    public void announcePeer(InetSocketAddress sender, byte[] infoHash, int port, byte[] token) {
        if (shutdown.get()) {
            log.warn("DHT 节点已关闭，无需查询");
            return;
        }
        if (!running) {
            log.warn("DHT 节点未启动，无需查询");
            return;
        }
        try {
            byte[] transactionId = DhtMessageEncoder.getTransactionId();
            byte[] msg = DhtMessageEncoder.buildAnnouncePeerQuery(transactionId, this.getNodeId(), infoHash, port, token);
            cache.put(ByteUtils.bytes2HexString(transactionId), msg);
            ByteBuf byteBuf = Unpooled.wrappedBuffer(msg);
            taskManager.getUdpServer().getChannel().writeAndFlush(new DatagramPacket(byteBuf, sender));
        } catch (Exception e) {
            log.error("[DHT]queryPeers error is {}", e.getMessage());
        }
    }

    /**
     * 存储键值对到DHT网络
     *
     * @return 存储成功返回true
     */

    public boolean storeDhtNodeCache() {
        Map<String, Object> map = new HashMap<>();
        map.put("id", getNodeId());
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        List<DhtNode> dhtNodeList = routingTable.getAllNode();
        dhtNodeList.stream().filter(DhtNode::isIpv4).forEach(node -> {
            buf.writeBytes(node.toNodeData());
        });
        byte[] byteArray4 = buf.toByteArray();
        if (byteArray4.length > 0) {
            map.put("nodes", byteArray4);
        }
        ByteArrayOutputStream buf6 = new ByteArrayOutputStream();
        dhtNodeList.stream().filter(DhtNode::isIpv6).forEach(node -> {
            buf6.writeBytes(node.toNodeData());
        });
        byte[] byteArray = buf6.toByteArray();
        if (byteArray.length > 0) {
            map.put("nodes6", buf6.toByteArray());
        }

        byte[] encode = BEncodeParser.encode(map);

        File dhtRouteTableCache = taskManager.getDhtRouteTableCache();
        if (!dhtRouteTableCache.getAbsoluteFile().getParentFile().exists()) {
            dhtRouteTableCache.getAbsoluteFile().getParentFile().mkdirs();
        }

        try (FileOutputStream outputStream = new FileOutputStream(dhtRouteTableCache);) {
            outputStream.write(encode);
            outputStream.flush();
        } catch (Exception e) {
            log.error("[DHT]存储DHT节点失败: {}", e.getMessage());
            return false;
        }
        return true;
    }


    public void findNode(DhtNode dhtNode, byte[] targetId) {
        if (shutdown.get()) {
            log.warn("DHT 节点已关闭，无需查询");
            return;
        }
        if (!running) {
            log.warn("DHT 节点未启动，无需查询");
            return;
        }
        try {
            byte[] transactionId = DhtMessageEncoder.getTransactionId();
            byte[] findNodeQuery = DhtMessageEncoder.buildFindNodeQuery(transactionId, this.getNodeId(), targetId);
            cache.put(ByteUtils.bytes2HexString(transactionId), findNodeQuery);
            ByteBuf byteBuf = Unpooled.wrappedBuffer(findNodeQuery);
            DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress(dhtNode.getIp(), dhtNode.getPort()));
            if (taskManager.printDhtLog()) {
                log.debug("[DHT]向 {} 发送 find_node 请求", dhtNode.getAddress());
            }
            dhtNode.updateRequestTime();
            taskManager.getUdpServer().getChannel().writeAndFlush(packet);
        } catch (Exception e) {
            log.error("[DHT]find node error is {}", e.getMessage());
        }

    }


    public void startFindNode(byte[] targetId) {
        if (shutdown.get()) {
            log.warn("DHT 节点已关闭，无需查询");
            return;
        }
        if (!running) {
            log.warn("DHT 节点未启动，无需查询");
            return;
        }
        if (taskManager.printDhtLog()) {
            log.debug("[DHT]开始查询节点: {}", ByteUtils.bytes2HexString(targetId));
        }

        byte[] transactionId = DhtMessageEncoder.getTransactionId();

        byte[] findNodeQueryData = DhtMessageEncoder.buildFindNodeQuery(transactionId, this.getNodeId(), targetId);

        cache.put(ByteUtils.bytes2HexString(transactionId), findNodeQueryData);

        ByteBuf byteBuf = Unpooled.wrappedBuffer(findNodeQueryData);
        for (String node : DHT_NODES) {
            try {
                NetUtils.IpPort ipPort = NetUtils.convertIpPort(node);
                String ip = ipPort.getIp();
                int port = ipPort.getPort();
                DatagramPacket packet = new DatagramPacket(byteBuf.copy(), new InetSocketAddress(ip, port));
                taskManager.getUdpServer().getChannel().writeAndFlush(packet);
                if (taskManager.printDhtLog()) {
                    log.debug("[DHT]发送查询节点ping: {}:{}", ip, port);
                }
                this.asyncPing(ip, port);
            } catch (RejectedExecutionException e) {
                if (!shutdown.get()) {
                    log.error("[DHT]startFindNode error is {}", e.getMessage());
                }
            } catch (Exception e) {
                log.error("[DHT]startFindNode error is {}", e.getMessage());
            }
        }
        byteBuf.copy();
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
     * 异步ping node 是否存活
     */

    public void asyncPing(String ip, int port) {
        if (shutdown.get()) {
            return;
        }
        if (!running) {
            log.warn("DHT 节点未启动，无需查询");
            return;
        }
        sendThreadPool.submit(() -> {
            try {
                byte[] transactionId = DhtMessageEncoder.getTransactionId();
                byte[] pingQuery = DhtMessageEncoder.buildPingQuery(transactionId, this.getNodeId());
//                cache.put(ByteUtils.bytes2HexString(transactionId), pingQuery);
                ByteBuf byteBuf = Unpooled.wrappedBuffer(pingQuery);
                if (taskManager.printDhtLog()) {
                    log.debug("[DHT]ping node: {}:{}", ip, port);
                }
                try {
                    DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress(ip, port));
                    taskManager.getUdpServer().getChannel().writeAndFlush(packet);
                } catch (Exception e) {
                    log.error("[DHT]error is {}", e.getMessage());
                }
            } catch (Exception e) {
                log.error("[DHT]error is {}", e.getMessage());
            }

        });

    }


    public int getNodeAmount() {
        return routingTable.getNodeAmount();
    }


    public void addPendingPeer(PendingPeer pendingPeer) {
        String infoHash = ByteUtils.bytes2HexString(pendingPeer.getFileNodeId()).toLowerCase();
        try {
            this.getFilePeersQueue(infoHash).put(pendingPeer);
        } catch (Exception e) {
            log.error("[DHT]添加peer失败: {}", e.getMessage());

        }
    }

    public DhtNode isContainDhtNode(NodeId nodeId) {
        return this.routingTable.isContainDhtNode(nodeId);
    }

    public void onFoundNodes(byte[] nodes) {
        if (nodes == null) {
            return;
        }
        if (nodes.length % 26 > 0) {
            log.error("[DHT]nodes长度错误: {}", nodes.length);
        }

        for (int i = 0; i < nodes.length; i += 26) {
            byte[] nodeData = new byte[26];
            System.arraycopy(nodes, i, nodeData, 0, 26);
            //前20字节为nodeid 后四字为ipv4 最后两个字节为端口号

            _onFoundNode(nodeData);
        }
    }

    public void onFoundNodes6(byte[] nodes6) {
        if (nodes6 == null) {
            return;
        }
        if (nodes6.length % 38 > 0) {
            log.error("[DHT]nodes6长度错误: {}", nodes6.length);
        }
        for (int i = 0; i < nodes6.length; i += 38) {
            byte[] nodeData = new byte[38];
            System.arraycopy(nodes6, i, nodeData, 0, 38);
            _onFoundNode(nodeData);
        }
    }

    private void _onFoundNode(byte[] nodeData) {
        //前20字节为nodeid 后四字为ipv4 最后两个字节为端口号
        //添加到路由表中
        NodeId nodeId = new NodeId(Arrays.copyOfRange(nodeData, 0, 20));
        DhtNode dhtNode = this.isContainDhtNode(nodeId);
        if (dhtNode == null) {
            dhtNode = DhtNode.parse(nodeData);
            taskManager.emitEvent(new DhtFindNodeEvent(dhtNode.getIp(), dhtNode.getPort()));
            //仅发送ping请求，不加入路由表
            this.asyncPing(dhtNode.getIp(), dhtNode.getPort());
        } else if (dhtNode.canRequest()) {
            dhtNode.updateRequestTime();
            this.asyncPing(dhtNode.getIp(), dhtNode.getPort());
        }
    }

    public void onGetPeersResponse(DictBEncodeElement root, DictBEncodeElement response, InetSocketAddress sender) {
        BEncodeElement values = response.get("values");
        //被查询的id
        byte[] nodeId = BEncodeParser.getBytes(response, "id");
        byte[] token = BEncodeParser.getBytes(response, "token");
        byte[] bytes = getCache().getIfPresent(ByteUtils.bytes2HexString(BEncodeParser.getBytes(root, "t")));
        if (bytes == null) {
            log.error("[DHT]缓存不存在: {}", bytes);
            return;
        }
        DictBEncodeElement decode = (DictBEncodeElement) BEncodeParser.decode(bytes);
        if (!"get_peers".equals(BEncodeParser.getString(decode, "q", StandardCharsets.US_ASCII))) {
            log.error("[DHT]请求类型错误: {}", decode);
            return;
        }

        DictBEncodeElement a = BEncodeParser.getDict(decode, "a");
        //请求的info_hash
        byte[] infoHashBytes = BEncodeParser.getBytes(a, "info_hash");
        // 宣告
        // 获取dht宣告列表。检测宣告间隔，是否可以进行宣告
        if (taskManager.needAnnounce(infoHashBytes) && this.canAnnounce(infoHashBytes, sender.getAddress().getHostAddress(), sender.getPort())) {
            this.announcePeer(sender, infoHashBytes, taskManager.getPort(), token);
        }


        if (values instanceof ArrayBEncodeElement valuesList) {
            for (BEncodeElement value : valuesList.getList()) {
                if (value instanceof StringBEncodeElement valueString) {
                    byte[] nodeData = valueString.getStringBytes();
                    PendingPeer pendingPeer = PendingPeer.parseFromDht(nodeData, infoHashBytes);
//                    log.debug("[DHT]寻找到peer: {}", pendingPeer);
                    taskManager.emitEvent(new DhtGetPeerEvent(infoHashBytes, pendingPeer.getIp(), pendingPeer.getPort()));
                    //保存到dhtManager
                    this.addPendingPeer(pendingPeer);
                } else {
                    log.error("[DHT]values类型错误: {}", value);
                }


            }
        } else {
            log.error("[DHT]values类型错误: {}", values);
        }


    }

    /**
     * 是否能宣告该节点
     *
     * @param infoHashBytes info_hash
     */
    private boolean canAnnounce(byte[] infoHashBytes, String ip, int port) {
        return dhtAnnounceManager.canAnnounce(infoHashBytes, ip, port);
    }

    /**
     * DHT 宣告成功
     */
    public void onAnnouncePeerResponse(byte[] bytes, String ip, int port) {
        dhtAnnounceManager.onAnnouncePeerResponse(bytes, ip, port);
    }

    public void shutdown() {
        if (shutdown.compareAndSet(false, true)) {
            running = false;
            // 关闭所有线程池
            sendThreadPool.shutdown();
            storeThreadPool.shutdown();
            checkNodeThreadPool.shutdown();
            // 关闭dht宣告管理器
            dhtAnnounceManager.shutdown();
            //清除缓存
            getCache().invalidateAll();
        }

    }
}
