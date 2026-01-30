package com.torrent4j.manager;

import com.torrent4j.dht.DhtManager;
import com.torrent4j.enums.*;
import com.torrent4j.exception.MseVCVerifyException;
import com.torrent4j.manager.event.*;
import com.torrent4j.model.*;
import com.torrent4j.model.message.send.TorrentHandshakeMessage;
import com.torrent4j.netty.handler.UdpTcpGlobalTrafficShapingHandler;
import com.torrent4j.server.TcpServer;
import com.torrent4j.server.UdpServer;
import com.torrent4j.server.message.PeerMessage;
import com.torrent4j.server.message.PeerOutGoingHandshakeMessage;
import com.torrent4j.utils.*;
import com.torrent4j.utils.bencode.DirectEncodeBytesElement;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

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

    private final ConcurrentHashMap<String, PendingPeer> pendingPeers = new ConcurrentHashMap<>();


    @Getter
    private final int port;

    /**
     * DHT管理器
     */
    @Getter
    private final DhtManager dhtManager;

    @Getter
    private final TrackerManager trackerManager;

    /**
     * 全局限速器
     */
    @Getter
    private final UdpTcpGlobalTrafficShapingHandler globalTrafficShapingHandler;

    private final TaskManagerConfig taskManagerConfig;

    private final AtomicLong lastFlushPieceTime = new AtomicLong(0);

    /**
     * 监听器
     */
    private final CopyOnWriteArrayList<TaskManagerListener> listeners = new CopyOnWriteArrayList<>();

    // 固定大小多线程池（核心线程=最大线程=EVENT_THREAD_COUNT，队列容量1000）
    private final ExecutorService eventExecutor = Executors.newFixedThreadPool(
            1,
            r -> {
                Thread thread = new Thread(r);
                thread.setName("taskmanager-event-dispatcher-" + thread.getId());
                thread.setDaemon(true); // 守护线程，不阻塞程序退出
                thread.setPriority(Thread.NORM_PRIORITY - 1); // 降低线程优先级，避免抢占下载核心线程的CPU
                return thread;
            }
    );

    //定时任务线程池 一个线程

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "speed-Scheduler");
        t.setDaemon(true);
        return t;
    });

    public TaskManager(int port) {
        this(port, TaskManagerConfig.defaultConfig());
    }

    public TaskManager(int port, TaskManagerConfig taskManagerConfig) {
        this.port = port;
        this.taskManagerConfig = taskManagerConfig;
        this.dhtManager = new DhtManager(this);
        this.trackerManager = new TrackerManager(this);
        globalTrafficShapingHandler = new UdpTcpGlobalTrafficShapingHandler(
                this,
                new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory()),
                0,
                0);
        globalTrafficShapingHandler.trafficCounter().start();
        this.tcpServer = new TcpServer(this);
        this.udpServer = new UdpServer(this);

        this.tcpServer.start();

        this.udpServer.start();
        if (taskManagerConfig.isEnableDht()) {
            this.startDhtNetwork();
        }

        scheduler.scheduleAtFixedRate(() -> {
            for (Task task : tasks.values()) {
                if (!task.isRunning()) {
                    continue;
                }
                if (task.getMetadataInfo() != null) {
                    long downloadSpeed = task.getDownloadSpeed();
                    long uploadSpeed = task.getUploadSpeed();
//                    log.info("port:{},task: {} downloadSpeed: {}KB/s uploadSpeed: {}KB/s", task.getTaskManager().getPort(), task.name(), downloadSpeed / 1024, uploadSpeed / 1024);
                    emitEvent(new TorrentDownloadSpeedEvent(task, downloadSpeed, task.getPieceManager().getDownloadedLength().get(), task.getMetadataInfo().getTotalLength()));
                    emitEvent(new TorrentUploadSpeedEvent(task, uploadSpeed, task.getPieceManager().getUploadedLength().get()));
                }
            }
        }, 0, 1000, TimeUnit.MILLISECONDS);

    }

    public PendingPeer getPendingPeer(String ip, int port) {
        return this.pendingPeers.get(PendingPeer.getMapKey(ip, port));
    }

    public void removePendingPeer(PendingPeer pendingPeer) {
        if (pendingPeer != null) {
            removePendingPeer(pendingPeer.getIp(), pendingPeer.getPort());
        }
    }

    public void finishedPendingPeer(PendingPeer pendingPeer) {
        if (pendingPeer != null) {
            removePendingPeer(pendingPeer.getIp(), pendingPeer.getPort());
        }
    }

    public void removePendingPeer(String ip, int port) {
        this.pendingPeers.remove(PendingPeer.getMapKey(ip, port));
    }

    public void addPendingPeer(PendingPeer pendingPeer) {
        if (pendingPeer != null) {
            this.pendingPeers.put(PendingPeer.getMapKey(pendingPeer.getIp(), pendingPeer.getPort()), pendingPeer);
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
     * @param event 事件
     */
    public void emitEvent(Event event) {
        if (event instanceof TorrentEvent torrentEvent) {
            Task task = getTask(torrentEvent.getInfoHash());
            if (task.getTaskConfig().isOnlyFetchMagnet()) {
                return;
            }
        }
        eventExecutor.submit(() -> {
            for (TaskManagerListener listener : listeners) {
                listener.onEvent(event);
            }
        });
    }


    public void removeTask(Task task) {
        tasks.remove(task.getInfoHash());
    }

    public void setConnectionMode(ConnectionMode connectionMode) {
        log.debug("setConnectionMode: {}", connectionMode);
        this.taskManagerConfig.setConnectionMode(connectionMode);
        //已连接的peer，不做修改
    }

    public void setServerEncryptionMode(ServerEncryptionMode serverEncryptionMode) {
        log.debug("setServerEncryptionMode: {}", serverEncryptionMode);
        this.taskManagerConfig.setServerEncryptionMode(serverEncryptionMode);
        //已连接的peer，不做修改
    }

    /**
     * 设置上传限速
     *
     * @param bytes 上传限速单位字节
     */
    public void uploadRateLimit(long bytes) {
        this.taskManagerConfig.setMaxUploadLimit(bytes);
        this.globalTrafficShapingHandler.setWriteLimit(bytes);
        tasks.values().forEach(v -> v.setUploadLimit(bytes));
    }

    /**
     * 设置下载限速
     *
     * @param bytes 下载限速单位字节
     */
    public void downloadRateLimit(long bytes) {
        this.taskManagerConfig.setMaxDownloadLimit(bytes);
        this.globalTrafficShapingHandler.setReadLimit(bytes);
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
        return this.download(magnetUrl, savePath, new TaskConfig());
    }

    /**
     * 添加磁力链接<br>
     * <a href="https://wiki.pulsedmedia.com/index.php/Magnet_URI_scheme">参考资料</a>
     *
     * @param magnetUrl 磁力链接
     * @param savePath  保存位置
     */
    public TorrentHandle download(String magnetUrl, File savePath, TaskConfig taskConfig) {
        //TODO 暂时忽略tracker相关
        //获取任务infoHash
        String infoHash = TorrentUtils.getMagnetInfoHash(magnetUrl).toLowerCase();
        Task task;
        if (existTorrentCache(infoHash)) {
            MetadataInfo metadataInfo = getTorrentCache(infoHash);
            task = new Task(this, metadataInfo, savePath, taskConfig);
        } else {
            task = new Task(this, infoHash, savePath, taskConfig);
        }

        this.tasks.put(infoHash.toLowerCase(), task);
        this.emitEvent(new TorrentAddEvent(task));

        task.start();
        return new TorrentHandle(task);
    }

    public TorrentHandle download(MetadataInfo metadataInfo, File savePath) {
        return this.download(metadataInfo, savePath, new TaskConfig());
    }


    public TorrentHandle download(MetadataInfo metadataInfo, File savePath, TaskConfig taskConfig) {


        //获取任务 infoHash
        Task task = new Task(this, metadataInfo, savePath, taskConfig);

        this.tasks.put(task.getInfoHash().toLowerCase(), task);
        this.emitEvent(new TorrentAddEvent(task));
        task.start();
        return new TorrentHandle(task);
    }


    /**
     * 添加种子文件<br>
     *
     * @param torrentFile 种子文件地址
     * @param savePath    保存位置
     */
    public TorrentHandle download(File torrentFile, File savePath) {
        return download(torrentFile, savePath, new TaskConfig());
    }


    /**
     * 添加种子文件<br>
     *
     * @param torrentFile 种子文件地址
     * @param savePath    保存位置
     */
    public TorrentHandle download(File torrentFile, File savePath, TaskConfig taskConfig) {
        //暂时忽略tracker相关
        //获取任务infoHash
        Task task = new Task(this, torrentFile, savePath, taskConfig);
        this.tasks.put(task.getInfoHash().toLowerCase(), task);
        task.start();
        return new TorrentHandle(task);
    }

    public TorrentHandle getTorrentHandle(String infoHashHex) {
        Task task = this.tasks.get(infoHashHex.toLowerCase());
        if (task == null) {
            return null;
        }
        return new TorrentHandle(task);
    }


    public Task getTask(String infoHash) {
        return this.tasks.get(infoHash.toLowerCase());
    }

    public Task getTask(byte[] infoHash) {
        return tasks.get(ByteUtils.bytes2HexString(infoHash).toLowerCase());
    }


    public List<Task> getRunningTasks() {
        return this.tasks.values().stream().filter(Task::isRunning).toList();
    }

    public MetadataInfo getMetadataInfo(File torrentFile) {
        return MetadataInfo.getMetadataInfo(torrentFile);
    }


    /**
     * 获取磁力链接信息
     *
     * @param url     磁力链接
     * @param timeout 超时时间 单位seconds
     */
    public MetadataInfo fetchMagnet(String url, int timeout) {

        String infoHash = TorrentUtils.getMagnetInfoHash(url);
        if (this.existTorrentCache(infoHash)) {
            return this.getTorrentCache(infoHash);
        }

        try {
            TaskConfig taskConfig = new TaskConfig();
            taskConfig.setOnlyFetchMagnet(true);
            TorrentHandle torrentHandle = this.download(url, null, taskConfig);
            long startTime = System.currentTimeMillis();
            while (true) {
                if (System.currentTimeMillis() - startTime > timeout * 1000L) {
                    torrentHandle.cancel();
                    return null;
                }
                if (torrentHandle.getMetadataInfo() != null) {
                    torrentHandle.cancel();
                    return torrentHandle.getMetadataInfo();
                } else {
                    Thread.sleep(100);
                }

            }
        } catch (Exception e) {
            log.error("fetchMagnet error is ", e);

            return null;
        }

    }

    private MetadataInfo getTorrentCache(String infoHash) {
        if (taskManagerConfig.getTaskCachePath() == null) {
            return null;
        }
        File file = new File(taskManagerConfig.getTaskCachePath(), infoHash + ".torrent");
        if (!file.exists()) {
            return null;
        }
        return MetadataInfo.getMetadataInfo(file);
    }

    public boolean existTorrentCache(String infoHash) {
        if (infoHash.contains("magnet")) {
            infoHash = TorrentUtils.getMagnetInfoHash(infoHash);
        }


        if (taskManagerConfig.getTaskCachePath() == null) {
            return false;
        }
        File file = new File(taskManagerConfig.getTaskCachePath(), infoHash + ".torrent");
        return file.exists();
    }


    /**
     * 发挥握手信息
     * <a href="https://www.bittorrent.org/beps/bep_0003.html">参考资料</a>
     */
    private void returnHandshakeMessage(Channel channel, Peer peer, byte[] nodeId) {
//        ByteBuf handshake = PeerMessageEncode.createHandshakeMessage(peer.getFileNodeId(), nodeId);
        channel.writeAndFlush(new PeerMessage(peer, new TorrentHandshakeMessage(peer, nodeId), channel));
//        log.debug("发送握手消息到: {}:{}", peer.getIp(), peer.getPort());
    }

    /**
     * 主动发送握手信息
     * <a href="https://www.bittorrent.org/beps/bep_0003.html">参考资料</a>
     */
    public void sendHandshakeMessage(Channel channel, PendingPeer pendingPeer, byte[] peerId) {
        PeerMessageEncryption peerMessageEncryption = pendingPeer.getPeerMessageEncryption();
        if (peerMessageEncryption == null) {
            ByteBuf handshake = PeerMessageEncode.createHandshakeMessage(pendingPeer.getFileNodeId(), peerId);
            channel.writeAndFlush(new PeerOutGoingHandshakeMessage(handshake, peerId, pendingPeer));
        } else {
            switch (peerMessageEncryption.getState()) {
                //如果是初始状态，则发送MSE握手信息
                case INIT -> peerMessageEncryption.sendPacket1(channel, pendingPeer, peerId);
                default -> throw new RuntimeException("state error");
            }
        }
    }

    public boolean isEnableUtPex() {
        return taskManagerConfig.isEnableUtPex();
    }

    public Peer onFrontMessage(Channel channel, String ip, int port, ByteBuf buf) {
        PendingPeer pendingPeer = getPendingPeer(ip, port);
        if (pendingPeer == null) {
            pendingPeer = new PendingPeer(ConnectionRole.SERVER, PeerSource.INCOME, ip, port);
            this.addPendingPeer(pendingPeer);
            if (getServerEncryptionMode() != ServerEncryptionMode.NOT_ENCRYPTION && !TorrentUtils.isPlainHandshake(ByteUtils.copyByteBuf2Bytes(buf))) {
                pendingPeer.initEncryption(this);
            }
        }
        //检查是否有未padding的数据
        this.checkPadding(buf, pendingPeer);
        if (buf.readableBytes() <= 0) {
            return null;
        }

        //检测该pendingPeer是否加密发送的握手
        if (pendingPeer.getPeerMessageEncryption() != null) {
            PendingPeer finalPendingPeer = pendingPeer;
            switch (pendingPeer.getPeerMessageEncryption().getState()) {
                //服务端才会进入该分支
                case INIT -> {
                    //发送公钥
                    if (pendingPeer.getRole() == ConnectionRole.SERVER) {
                        finalPendingPeer.setTempBuf(Unpooled.copiedBuffer(buf));
                        // 清空原 buf（避免后续重复处理）
                        buf.skipBytes(buf.readableBytes());
                        if (finalPendingPeer.getScheduledFuture() != null) {
                            finalPendingPeer.getScheduledFuture().cancel(false);
                        }

                        // 启动延迟任务（500ms 足够收完 Packet 2）
                        // 等待2秒收到所有消息
                        ScheduledFuture<?> schedule = scheduler.schedule(() -> {
                            try {
                                finalPendingPeer.getPeerMessageEncryption().onPacket1(channel, finalPendingPeer.getTempBuf(), finalPendingPeer, getDhtManager().getNodeId());
                            } catch (Exception e) {
                                log.warn("MSE handshake failed for {}:{}", ip, port, e);
                            } finally {

                                finalPendingPeer.clearTempBuf();
                            }
                        }, 5000, TimeUnit.MILLISECONDS);
                        finalPendingPeer.setScheduledFuture(schedule);


                    } else {
                        return null;
                    }
                    return null;
                }


                //发送了公钥等待公钥
                case WAITING_FOR_PUBLIC_KEY -> {
                    //收到公钥,然后发送握手消息
                    pendingPeer.getPeerMessageEncryption().onPacket2(channel, buf, pendingPeer, getDhtManager().getNodeId());
                    return null;
                }
                //公钥交换完成，处理 pakcet4
                case PUBLIC_KEY_EXCHANGED -> {
                    try {
                        // 收到对方握手消息，握手结束
                        if (pendingPeer.getRole() == ConnectionRole.CLIENT) {
                            pendingPeer.getPeerMessageEncryption().onPacket4(buf, pendingPeer);
                        } else if (pendingPeer.getRole() == ConnectionRole.SERVER) {
                            if (pendingPeer.getPeerMessageEncryption().getState() == MseHandshakeState.HANDSHAKE_COMPLETED) {
//                                log.error("已经完成了");
                                //donothing 比特彗星会进入该分支
                            } else {
                                //该分支会收到正常握手，13426974546f7272656e742070726f746f636f6c...
                                byte[] handshakeBytes = pendingPeer.getPeerMessageEncryption().onPacket3(channel, buf, this.getTaskInfoHashList(), pendingPeer, getDhtManager().getNodeId());
                                if (handshakeBytes != null && handshakeBytes.length >= 68) {
                                    return onHandshakeMessage(channel, ip, port, Unpooled.wrappedBuffer(handshakeBytes));
                                }
                                return null;
                            }


                        }
                    } catch (MseVCVerifyException e) {
                        //TODO 确认这个分支是否有问题
                        this.reConnectPeer(pendingPeer);
                        throw e;
                    }
                    return null;
                }

                case HANDSHAKE_COMPLETED -> {

                    if (printMseLog()) {
                        log.debug("加密链接握手请求：buf length:{}", buf.readableBytes());
                    }
                    if (buf.readableBytes() < 68) {
                        return null;
                    }
                    // 解析握手数据
                    byte[] handshakeByte = new byte[68];
                    buf.readBytes(handshakeByte);
                    if (TorrentUtils.isPlainHandshake(handshakeByte)) {
                        //异常情况明文，此时直接将pendingpeer的加密器置空（明文模式
                        log.debug("异常情况,明文,peerId:{}", new String(Arrays.copyOfRange(handshakeByte, 48, 68)));
                        pendingPeer.setPeerMessageEncryption(null);
                        return onHandshakeMessage(channel, ip, port, Unpooled.wrappedBuffer(handshakeByte));
                    } else {
                        byte[] decrypt = pendingPeer.getPeerMessageEncryption().decrypt(handshakeByte);
                        return onHandshakeMessage(channel, ip, port, Unpooled.wrappedBuffer(decrypt));
                    }

                }
                case HANDSHAKE_FAILED -> {
                    //TODO
                    log.error("mse握手失败");

                    return null;
                }
                default -> {
                    log.error("未知的握手状态");
                    return null;
                }

            }
        } else {
            if (!TorrentUtils.isPlainHandshake(ByteUtils.copyByteBuf2Bytes(buf))) {
                NettyUtils.closeChannel(channel);
                return null;
            }
            if (buf.readableBytes() < 68) {
                log.warn("{}:{},握手消息,但buf长度不足68,buf length:{}", ip, port, buf.readableBytes());
                return null;
            }
            return onHandshakeMessage(channel, ip, port, buf);
        }


    }

    public ServerEncryptionMode getServerEncryptionMode() {
        return taskManagerConfig.getServerEncryptionMode();
    }

    private void checkPadding(ByteBuf buf, PendingPeer pendingPeer) {
        if (pendingPeer.getPeerMessageEncryption() == null) {
            return;
        }

        int restPaddingLength = pendingPeer.getPeerMessageEncryption().getRestPaddingLength();
        if (restPaddingLength > 0) {
            byte[] padding = new byte[Math.min(restPaddingLength, buf.readableBytes())];
            buf.readBytes(padding);
            pendingPeer.getPeerMessageEncryption().decrypt(padding);
            pendingPeer.getPeerMessageEncryption().setRestPaddingLength(restPaddingLength - padding.length);
        }
    }

    private List<byte[]> getTaskInfoHashList() {
        return tasks.values().stream().map(Task::getInfoHashBytes).toList();
    }


    /**
     * 处理握手消息
     *
     */
    public Peer onHandshakeMessage(Channel channel, String ip, int port, ByteBuf buf) {
        if (printPeerMessageLog()) {
            log.debug("收到握手消息: {}", ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(buf)));
        }
        PeerHandshakeMessageDecode decode = PeerMessageDecode.decodeHandshakeMessage(buf);
        byte[] infoHashBytes = decode.getInfoHashBytes();
        String fileInfoHash = ByteUtils.bytes2HexString(infoHashBytes);
        if (printPeerMessageLog()) {
            log.debug("对方文件 infoHash : {}", fileInfoHash);
            log.debug("对方Peer ID: {},String:{}", ByteUtils.bytes2HexString(decode.getPeerIdBytes()), new String(decode.getPeerIdBytes()));
            log.debug("对方地址: {}:{}", ip, port);
        }

        //查找 task
        Task task = getTask(decode.getInfoHashBytes());
        if (task == null) {
            log.warn("握手消息: {}", ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(buf)));
            log.warn("未找到任务,infoHash:{}", fileInfoHash);
            NettyUtils.closeChannel(channel);
            return null;
        }
        if (!task.isRunning()) {
            log.debug("任务未在运行,infoHash:{}", fileInfoHash);
            NettyUtils.closeChannel(channel);
            return null;
        }
        PendingPeer pendingPeer = getPendingPeer(ip, port);
        if (pendingPeer != null) {
            pendingPeer.setFileNodeId(decode.getInfoHashBytes());
            this.finishedPendingPeer(pendingPeer);
        }
        Peer peer;
        if (pendingPeer == null || pendingPeer.getRole() == ConnectionRole.SERVER) {
            // encryption相关逻辑,如果是加密握手，则先生成pendingPeer，并且返回握手消息

            peer = task.getPeer(ip, port);
            // 没有则直接生成peer并挂载到Task对象中,并且发送握手消息
            if (peer == null) {
                if (pendingPeer != null) {
                    peer = Peer.from(pendingPeer);
                } else {
                    peer = Peer.from(infoHashBytes, PeerSource.INCOME, ip, port);
                }
            }
            task.addPeer(peer);
            //收到握手后初始化会话
            PeerSessionManager.initSession(channel, peer, pendingPeer);
            this.returnHandshakeMessage(channel, peer, getDhtManager().getNodeId());
        } else {
            // 存在则生成peer并挂载到Task对象中，并且删除待连接对象
            peer = task.getPeer(ip, port);
            if (peer == null) {
                peer = Peer.from(pendingPeer);
            }
            task.addPeer(peer);
            //收到握手后初始化会话
            PeerSessionManager.initSession(channel, peer, pendingPeer);
        }
        peer.onHandshakeDone(decode);

        return peer;


    }

    /**
     * 重连阶段
     */
    public void reConnectPeer(PendingPeer pendingPeer) {
        if (pendingPeer.getRole() == ConnectionRole.SERVER) {
            return;
        }

        try {
//        log.debug("准备重连: {}:{}", pendingPeer.getIp(), pendingPeer.getPort());
            //结束这次尝试，重新连接
            ConnectionAttempt connectionAttempt = pendingPeer.getConnectionAttempt();
            if (connectionAttempt == null) {
                log.warn("异常情况：role is {}", pendingPeer.getRole());
                return;
            }
            ConnectionMode thisConnectionMode = connectionAttempt.getMode();
            boolean thisIsEncrypted = pendingPeer.getConnectionAttempt().isEncrypted();
            pendingPeer.finishThisAttempt();
            if (pendingPeer.getFileNodeId() == null) {
                return;
            }
            Task task = getTask(pendingPeer.getInfoHashHex());
            if (task == null) {
                return;
            }
            if (task.getTaskManager().taskManagerConfig.isEnableSavePeerInteractionLog()) {
                Peer peer = task.getPeer(pendingPeer.getIp(), pendingPeer.getPort());
                if (peer != null) {
                    peer.addInteractionLog(new InteractionLogItem(
                            PeerMessageTypeEnum.CONNECT,
                            false,
                            System.currentTimeMillis(),
                            "connect failed",
                            thisConnectionMode,
                            thisIsEncrypted,
                            0));
                }
            }


            if (!task.isRunning()) {
                return;
            }

            task.connectToPeer(pendingPeer);
        } catch (Exception e) {
            log.error("重连失败", e);
        }

    }

    /**
     * 缓存元数据文件至本地
     */
    public void cacheMetadataFile(MetadataInfo metadataInfo) {

        File torrentFile = new File(taskManagerConfig.getTaskCachePath(), metadataInfo.getInfoHashHex() + ".torrent");

        if (!torrentFile.getAbsoluteFile().getParentFile().exists()) {
            torrentFile.getAbsoluteFile().getParentFile().mkdirs();
        }

        try (FileOutputStream fos = new FileOutputStream(torrentFile)) {
            Map<String, Object> map = new HashMap<>();
            map.put("info", new DirectEncodeBytesElement(metadataInfo.getMetadataBytes()));
            fos.write(BEncodeParser.encode(map));
            fos.flush();
            log.debug("缓存文件成功: {}", torrentFile.getAbsolutePath());
        } catch (IOException e) {
            log.error("error is", e);
        }

    }


    public boolean printMseLog() {
        if (taskManagerConfig == null) {
            return true;
        }
        if (taskManagerConfig.getLogConfig() == null) {

            return true;
        }
        if (!taskManagerConfig.getLogConfig().isEnable()) {
            return false;
        }
        return taskManagerConfig.getLogConfig().isEnableMse();
    }

    public boolean printPeerMessageLog() {
        if (taskManagerConfig == null) {
            return true;
        }
        if (taskManagerConfig.getLogConfig() == null) {

            return true;
        }
        if (!taskManagerConfig.getLogConfig().isEnable()) {
            return false;
        }
        return taskManagerConfig.getLogConfig().isEnablePeerMessage();
    }


    public boolean printUtpLog() {
        if (taskManagerConfig == null) {
            return true;
        }
        if (taskManagerConfig.getLogConfig() == null) {

            return true;
        }
        if (!taskManagerConfig.getLogConfig().isEnable()) {
            return false;
        }
        return taskManagerConfig.getLogConfig().isEnableUtp();
    }

    public boolean printTrackerLog() {
        if (taskManagerConfig == null) {
            return true;
        }
        if (taskManagerConfig.getLogConfig() == null) {

            return true;
        }
        if (!taskManagerConfig.getLogConfig().isEnable()) {
            return false;
        }
        return taskManagerConfig.getLogConfig().isEnableTracker();

    }


    public boolean printDhtLog() {
        if (taskManagerConfig == null) {
            return true;
        }
        if (taskManagerConfig.getLogConfig() == null) {

            return true;
        }
        if (!taskManagerConfig.getLogConfig().isEnable()) {
            return false;
        }
        return taskManagerConfig.getLogConfig().isEnableUtp();
    }

    public boolean printLsdLog() {
        if (taskManagerConfig == null) {
            return true;
        }
        if (taskManagerConfig.getLogConfig() == null) {

            return true;
        }
        if (!taskManagerConfig.getLogConfig().isEnable()) {
            return false;
        }
        return taskManagerConfig.getLogConfig().isEnableLsd();
    }

    protected boolean canFlushPiece() {
        return System.currentTimeMillis() - lastFlushPieceTime.get() > 15 * 1000;
    }

    protected void flushPieceOnce() {
        lastFlushPieceTime.set(System.currentTimeMillis());
    }

    public String getNodeIdHex() {
        return ByteUtils.bytes2HexString(getDhtManager().getNodeId());
    }

    public byte[] getNodeIdBytes() {
        return getDhtManager().getNodeId();
    }

    public Tracker addTracker(String address) {
        return trackerManager.addTracker(address);
    }

    public void addTrackers(List<String> addresses) {
        addresses.forEach(this::addTracker);
    }

    public List<String> getRunningInfoHashHexList() {
        return tasks.values().stream().filter(Task::isRunning).map(Task::getInfoHash).toList();
    }

    public void shutdown() {
        // 1. 停止所有任务
        tasks.values().forEach(Task::stop);
        // 2. 关闭所有服务
        dhtManager.shutdown();
        trackerManager.shutdown();
        tcpServer.shutdown();
        udpServer.shutdown();
    }

    /**
     * 是否需要宣告（stop或者仅获取magent metadata时不需要
     *
     * @param infoHash 任务的infoHash
     * @return 是否需要宣告
     */
    public boolean needAnnounce(byte[] infoHash) {
        Task task = getTask(infoHash);
        if (task == null) {
            return false;
        }
        if (task.isStopped()) {
            return false;
        }
        if (task.getTaskConfig().isOnlyFetchMagnet()) {
            return false;
        }
        return true;
    }

    public boolean isEnableDht() {
        return taskManagerConfig.isEnableDht();
    }

    public boolean isEnableLsd() {
        return taskManagerConfig.isEnableLsd();
    }

    public File getTaskCachePath() {
        return taskManagerConfig.getTaskCachePath();
    }

    public File getDhtRouteTableCache() {
        return taskManagerConfig.getDhtRouteTableCache();
    }

    public boolean isEnableTracker() {
        return taskManagerConfig.isEnableTracker();
    }

    public int getPeerBaseConcurrentBlockRequests() {
        return taskManagerConfig.getPeerBaseConcurrentBlockRequests();
    }

    public boolean isEnableSavePeerInteractionLog() {
        return taskManagerConfig.isEnableSavePeerInteractionLog();
    }

    public void setEnableUtPex(boolean enableUtPex) {
        taskManagerConfig.setEnableUtPex(enableUtPex);
    }

    public void setEnableLsd(boolean enableLsd) {
        taskManagerConfig.setEnableLsd(enableLsd);
    }

    public TaskManagerConfig.LogConfig getLogConfig() {
        return taskManagerConfig.getLogConfig();
    }

    public void setEnableTracker(boolean enableTracker) {
        taskManagerConfig.setEnableTracker(enableTracker);
    }

    public void setEnableSavePeerInteractionLog(boolean enableSavePeerInteractionLog) {
        taskManagerConfig.setEnableSavePeerInteractionLog(enableSavePeerInteractionLog);
    }

    public void setEnableDht(boolean enableDht) {
        // dht暂停
        if (enableDht) {
            dhtManager.start();
        } else {
            dhtManager.stop();
        }
        taskManagerConfig.setEnableDht(enableDht);
    }

    public long getMaxUploadLimit() {
        return taskManagerConfig.getMaxUploadLimit();
    }

    public ConnectionMode getConnectionMode() {
        return taskManagerConfig.getConnectionMode();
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


    //TODO 定时清理pendingPeer
}

