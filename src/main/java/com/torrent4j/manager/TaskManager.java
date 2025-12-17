package com.torrent4j.manager;

import com.torrent4j.dht.DhtManager;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.manager.event.EventData;
import com.torrent4j.manager.event.TaskManagerListener;
import com.torrent4j.manager.taskevent.MetadataReceivedEvent;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.PeerHandshakeMessageDecode;
import com.torrent4j.model.TorrentHandle;
import com.torrent4j.server.TcpServer;
import com.torrent4j.server.UdpServer;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.PeerMessageDecode;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufHolder;
import io.netty.channel.*;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.DatagramPacket;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.traffic.GlobalTrafficShapingHandler;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.Objects;
import java.util.concurrent.*;

@Slf4j
public class TaskManager {
    /**
     * task列表
     */
    private final ConcurrentHashMap<String, Task> tasks = new ConcurrentHashMap<>();
    /**
     * tcp 连接控制器 （peer都是tcp连接
     */
    @Getter
    private final TcpServer tcpServer;
    @Getter
    private final UdpServer udpServer;


    @Getter
    private final int port;

    /**
     * 连接模式
     * 1 tcp 2 utp 3 tcp+utp
     */
    @Setter
    @Getter
    private int connectionMode = 1;
    /**
     * DHT实例
     */
    @Getter
    private final DhtManager dhtManager;

    /**
     * 全局限速器
     */
    @Getter
    private final GlobalTrafficShapingHandler globalTrafficShapingHandler;


    /**
     * 监听器
     */
    private static final CopyOnWriteArrayList<TaskManagerListener> listeners = new CopyOnWriteArrayList<>();

    // 固定大小多线程池（核心线程=最大线程=EVENT_THREAD_COUNT，队列容量1000）
    private static final ExecutorService eventExecutor = Executors.newFixedThreadPool(
            4,
            r -> {
                Thread thread = new Thread(r);
                thread.setName("taskmanager-event-dispatcher-" + thread.getId());
                thread.setDaemon(true); // 守护线程，不阻塞程序退出
                thread.setPriority(Thread.NORM_PRIORITY - 1); // 降低线程优先级，避免抢占下载核心线程的CPU
                return thread;
            }
    );


    public TaskManager(int port) {

        this(port, true);

    }

    public TaskManager(int port, boolean startDhtNetwork) {
        this.port = port;
        this.dhtManager = new DhtManager(this);
        globalTrafficShapingHandler = new UdpGlobalTrafficShapingHandler(new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory()), 0, 0);
        globalTrafficShapingHandler.trafficCounter().start();
        this.tcpServer = new TcpServer(dhtManager.getNodeId(), port, this);
        this.udpServer = new UdpServer(dhtManager.getNodeId(), port, this);

        this.tcpServer.start();

        this.udpServer.start();
        if (startDhtNetwork) {
            this.startDhtNetwork();
        }
    }

    public void addListener(TaskManagerListener listener) {
        listeners.add(listener);
    }

    public void removeListener(TaskManagerListener listener) {
        listeners.remove(listener);
    }


    /**
     * 推送事件，一般由内部触发
     *
     * @param eventData 事件
     */
    public void emitEvent(EventData eventData) {
        eventExecutor.submit(() -> {
            for (TaskManagerListener listener : listeners) {
                listener.onEvent(eventData);
            }
        });
    }


    public void removeTask(Task task) {
        tasks.remove(task.getInfoHash());
    }


    public static class UdpGlobalTrafficShapingHandler extends GlobalTrafficShapingHandler {

        public UdpGlobalTrafficShapingHandler(ScheduledExecutorService executor, long writeLimit, long readLimit) {
            super(executor, writeLimit, readLimit);
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            super.write(ctx, msg, promise);
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            super.channelRead(ctx, msg);
        }

        @Override
        protected long calculateSize(Object msg) {
            if (msg instanceof DatagramPacket) {
                return ((DatagramPacket) msg).content().readableBytes();
            }
            if (msg instanceof ByteBuf) {
                return ((ByteBuf) msg).readableBytes();
            }
            if (msg instanceof ByteBufHolder) {
                return ((ByteBufHolder) msg).content().readableBytes();
            }
            if (msg instanceof FileRegion) {
                return ((FileRegion) msg).count();
            }

            return -1;
        }
    }


    /**
     * 设置上传限速
     *
     * @param bytes
     */
    public void downloadRateLimit(long bytes) {
        this.globalTrafficShapingHandler.setWriteLimit(bytes);
//        this.getUdpGlobalTrafficShapingHandler().setWriteLimit(bytes);
    }

    public void uploadRateLimit(long bytes) {
        this.globalTrafficShapingHandler.setReadLimit(bytes);
//        this.getUdpGlobalTrafficShapingHandler().setReadLimit(bytes);
    }


    /**
     * 启动dht网络
     */
    public void startDhtNetwork() {
        //启动dht网络
        dhtManager.start();
    }

    /**
     * 添加磁力链接<br>
     * <a href="https://wiki.pulsedmedia.com/index.php/Magnet_URI_scheme">参考资料</a>
     *
     * @param magnetUrl 磁力链接
     * @param savePath  保存位置
     */
    public TorrentHandle download(String magnetUrl, File savePath) {
        //暂时忽略tracker相关
        //获取任务infoHash
        String infoHash = getMagnetInfoHash(magnetUrl).toUpperCase();

//        Task task = new Task(infoHash, pieceManager, metadataPieceManager, peersConnectionManager);
        Task task = new Task(this, infoHash, savePath);
        task.initPeerManager(tcpServer, udpServer);
        this.tasks.put(infoHash.toUpperCase(), task);
        task.startFindPeer(this.dhtManager);
        return new TorrentHandle(task);
    }

    public TorrentHandle download(MetadataInfo metadataInfo, File savePath) {
        //暂时忽略tracker相关
        //获取任务infoHash
        Task task = new Task(this, metadataInfo, savePath);
        task.initPeerManager(tcpServer, udpServer);
        this.tasks.put(task.getInfoHash().toUpperCase(), task);
        task.startFindPeer(this.dhtManager);
        return new TorrentHandle(task);
    }

    public TorrentHandle getTorrentHandle(String infoHashHex) {
        return new TorrentHandle(this.tasks.get(infoHashHex));
    }



    /**
     * 添加种子文件<br>
     *
     * @param torrentFile 种子文件地址
     * @param savePath    保存位置
     */
    public TorrentHandle download(File torrentFile, File savePath) {
        //暂时忽略tracker相关
        //获取任务infoHash
        Task task = new Task(this, torrentFile, savePath);
        task.initPeerManager(tcpServer, udpServer);
        this.tasks.put(task.getInfoHash().toUpperCase(), task);
        task.startFindPeer(this.dhtManager);
        return new TorrentHandle(task);
    }

    /**
     * 从本地文件中恢复任务
     *
     * @param resumeFilePath 恢复文件路径
     */
    public TorrentHandle resumeTask(String resumeFilePath) {
        //TODO
        return null;
    }


    private static String getMagnetInfoHash(String magnetUrl) {
        if (magnetUrl == null || magnetUrl.isEmpty()) {
            throw new RuntimeException("magnetUrl is null");
        }
        if (Objects.equals(magnetUrl.length(), 40)) {
            return magnetUrl;
        }
        return magnetUrl.substring(magnetUrl.indexOf("btih:") + 5, magnetUrl.indexOf("btih:") + 45).toUpperCase();
    }


    public Task getTask(String infoHash) {
        return this.tasks.get(infoHash.toUpperCase());
    }

    public Task getRunningTask(String infoHash) {
        //TODO
        return this.tasks.get(infoHash.toUpperCase());
    }


    @Data
    public static class FetchMagnetResult {
        private MetadataInfo metadataInfo;
    }

    /**
     * 获取磁力链接信息
     *
     * @param url     磁力链接
     * @param timeout 超时时间 单位seconds
     */
    public MetadataInfo fetchMagnet(String url, int timeout) {
        try {
            TorrentHandle torrentHandle = this.download(url, null);
            FetchMagnetResult fetchMagnetResult = new FetchMagnetResult();
            CountDownLatch countDownLatch = new CountDownLatch(1);
            torrentHandle.addListener(torrentEventData -> {
                if (torrentEventData instanceof MetadataReceivedEvent) {
                    torrentHandle.stop();
                    fetchMagnetResult.setMetadataInfo(torrentHandle.getMetadataInfo());

                    torrentHandle.removeTask();
                    countDownLatch.countDown();
                }
            });
            countDownLatch.await(timeout, TimeUnit.SECONDS);
            return fetchMagnetResult.getMetadataInfo();
        } catch (Exception e) {
            log.error("fetchMagnet error is ", e);
            return null;
        }

    }

    /**
     * 处理握手消息
     *
     */
    public Peer onHandshakeMessage(Channel channel, String ip, int port, ByteBuf buf) {

        log.info("收到握手消息: {}", ByteUtils.bytes2HexString(ByteUtils.byteBuf2Bytes(buf)));
        PeerHandshakeMessageDecode decode = PeerMessageDecode.decodeHandshakeMessage(buf);
        log.info("对方文件infohash : {}", ByteUtils.bytes2HexString(decode.getInfoHashBytes()));
        log.info("对方Peer ID: {}", ByteUtils.bytes2HexString(decode.getPeerIdBytes()));
        log.info("对方地址: {}:{}", ip, port);
        //初始化peer
        Task task = getRunningTask(ByteUtils.bytes2HexString(decode.getInfoHashBytes()));
        if (task == null) {
            log.error("未找到任务");
            if (channel instanceof SocketChannel) {
                channel.close();
            }
        }

        Peer peer = task.getOrCreatePeer(ip, port);
        PeerSessionManager.initSession(channel, peer);
        task.addPeer(peer);

        peer.onHandshakeMessage(decode);

        return peer;


    }

//    public void removeTorrent(TorrentHandle handle);
//    public void pause(TorrentHandle handle);
//    public void resume(TorrentHandle handle);
//
//    // 2. 状态获取
//    public TorrentStatus getStatus(TorrentHandle handle);
//    public List<TorrentHandle> getTorrents();
//
//    // 3. 配置管理
//    public void setDownloadLimit(int kbps){
//
//    }
//    public void setUploadLimit(int kbps);
//    public void setMaxConnections(int count);
//
//    // 4. DHT支持
//    public void enableDHT(boolean enable);
//    public void addDhtNode(String host, int port);
//
//    // 5. 文件操作
//    public void setFilePriority(TorrentHandle handle,
//                                int fileIndex, int priority);
}
