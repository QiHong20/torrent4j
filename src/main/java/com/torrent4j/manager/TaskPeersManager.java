package com.torrent4j.manager;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.manager.event.TorrentPeerStatusEvent;
import com.torrent4j.model.InteractionLogItem;
import com.torrent4j.model.Peer;
import com.torrent4j.model.PendingPeer;
import com.torrent4j.model.UtPexNode;
import com.torrent4j.model.message.send.TorrentHaveMessage;
import com.torrent4j.server.TcpServer;
import com.torrent4j.server.UdpServer;
import com.torrent4j.utils.NetUtils;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * 任务的节点连接管理器
 */
@Slf4j
public class TaskPeersManager {

    @Getter
    private final Task task;

    // ewma系数
    private final double ALPHA = 0.2;

    /**
     * ip:port => peer
     */
    private final Map<String, Peer> peerMap = new ConcurrentHashMap<>();

    // 单线程定时任务池（核心：仅 1 个线程）
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "peer-speed-calculator");
        t.setDaemon(true); // 守护线程，不阻塞程序退出
        return t;
    });


    protected TaskPeersManager(Task task) {
        this.task = task;
        scheduler.scheduleAtFixedRate(this::calculateAllPeerSpeed, 1000, 1000, TimeUnit.MILLISECONDS);

    }

    /**
     * 批量计算所有 Peer 的速度
     */
    private void calculateAllPeerSpeed() {
        long currentTime = System.currentTimeMillis();

        // 从全局 Peer 管理器中获取所有在线 Peer（需替换为你的 Peer 存储逻辑）
        List<Peer> activePeers = getActivePeers();
        if (activePeers.isEmpty()) {
            return;
        }

        // 遍历所有 Peer 批量计算（无锁，仅读/写 volatile 变量）
        for (Peer peer : activePeers) {
            long lastTime = peer.getLastSpeedSampleTime();
            // 首次采样：初始化时间戳，速度为 0
            if (lastTime == 0) {
                peer.setLastSpeedSampleTime(currentTime);
                peer.setDownloadSpeed(0);
                peer.setUploadSpeed(0);
                continue;
            }

            // 计算时间差（毫秒），避免除以 0
            long timeDiff = currentTime - lastTime;
            if (timeDiff < 100) { // 忽略短时间间隔（避免速度异常）
                continue;
            }

            // 计算增量字节数
            long downloadDiff = peer.getDownloaded().get() - peer.getLastSampleDownloaded();
            long uploadDiff = peer.getUploaded().get() - peer.getLastSampleUploaded();

            // 速度 = 增量字节数 / 时间差（秒）
            long downloadSpeed = (long) (downloadDiff / (timeDiff / 1000.0));
            long uploadSpeed = (long) (uploadDiff / (timeDiff / 1000.0));


            peer.setEwmaUploadSpeed(ALPHA * uploadDiff + (1 - ALPHA) * peer.getEwmaUploadSpeed());
            peer.setEwmaDownloadSpeed(ALPHA * downloadDiff + (1 - ALPHA) * peer.getEwmaDownloadSpeed());

            // 更新 Peer 速度和采样信息
            peer.setDownloadSpeed(downloadSpeed);
            peer.setUploadSpeed(uploadSpeed);
            peer.setLastSpeedSampleTime(currentTime);
            // 记录本次累计值，用于下次计算增量
            peer.setLastSampleDownloaded(peer.getDownloaded().get());
            peer.setLastSampleUploaded(peer.getUploaded().get());

            task.emitEvent(new TorrentPeerStatusEvent(peer, task));
        }
    }


    /**
     * 批量操作
     *
     * @param consumer 消费者
     */
    public void batchOperation(Consumer<Peer> consumer) {
        peerMap.values().stream()
                .filter(Peer::isConnecting)
                .forEach(consumer);
    }


    private TaskManager getTaskManager() {
        return task.getTaskManager();
    }

    /**
     * 主动 连接 一个节点 <br>
     * utp&Tcp 混合模式都由该方法统一检测并尝试
     */
    public synchronized void connectToPeer(PendingPeer pendingPeer) {
        if (!task.isRunning()) {
            return;
        }
        PendingPeer pendingPeerExist = getTaskManager().getPendingPeer(pendingPeer.getIp(), pendingPeer.getPort());
        if (pendingPeerExist != null && pendingPeerExist != pendingPeer) {
            return;
        }
        Peer peer = peerMap.get(peerMapKey(pendingPeer.getIp(), pendingPeer.getPort()));
        //已连接或者TODO 黑名单
        if (peer != null) {
            if (peer.isConnecting()) {
                return;
            }

            //判断是否连接该 peer
            if (!peer.canConnect()) {
                return;
            }

        } else {
            peer = Peer.from(pendingPeer);
            task.addPeer(peer);
        }
        //添加至 pendingPeer
        getTaskManager().addPendingPeer(pendingPeer);
        //判断是否可以连接并且切换成下一次要连接的模式
        if (!pendingPeer.canToNextConnect(getTaskManager())) {
            //不允许则退出。
//            getTaskManager().removePendingPeer(pendingPeer);
//            log.debug("停止重连：{}:{}", pendingPeer.getIp(), pendingPeer.getPort());
            peer.incrementFailedCount();
            return;
        }
        log.debug("准备连接{},来源:{},连接模式：{}，是否加密:{}", pendingPeer.getIpPort(), pendingPeer.getSource(), pendingPeer.getConnectionAttempt().getMode(), pendingPeer.getConnectionAttempt().isEncrypted());
        if (task.getTaskManager().getTaskManagerConfig().isEnableSavePeerInteractionLog()) {
            peer.addInteractionLog(new InteractionLogItem(
                    PeerMessageTypeEnum.CONNECT,
                    false,
                    System.currentTimeMillis(),
                    "connect",
                    pendingPeer.getConnectionAttempt().getMode(),
                    pendingPeer.getConnectionAttempt().isEncrypted(),
                    0));
        }


        switch (pendingPeer.getConnectionAttempt().getMode()) {
            case TCP -> //发起 tcp 连接
                    this.tcpConnect(pendingPeer);
            case UTP -> //发起 utp 连接
                    this.utpConnect(pendingPeer);
        }


    }

    private void utpConnect(PendingPeer pendingPeer) {
        Channel channel = getTaskManager().getUdpServer().getChannel();
        getTaskManager().sendHandshakeMessage(channel, pendingPeer, task.getTaskManager().getDhtManager().getNodeId());
    }

    private void tcpConnect(PendingPeer pendingPeer) {


        this.getTcpServer()
                .connect(pendingPeer.getIp(), pendingPeer.getPort())
                .addListener((ChannelFuture future) -> {
                    if (future.isSuccess()) {
                        //发送握手
                        getTaskManager().sendHandshakeMessage(future.channel(), pendingPeer, task.getTaskManager().getDhtManager().getNodeId());
                    } else {


                        task.getTaskManager().reConnectPeer(pendingPeer);
//                        log.debug("连接peer失败: {}, 原因: {},now PeerSize={}", pendingPeer, future.cause().getMessage(), peerMap.size());
                    }
                });
    }


    protected void addPeer(Peer peer) {
        this.peerMap.put(peerMapKey(peer), peer);
    }

    public void pause() {
        peerMap.values().forEach(Peer::pause);
    }


    public void stop() {
        peerMap.values().forEach(Peer::closeConnection);
    }

    public void resume() {
        peerMap.values().forEach(Peer::resume);
    }


    private TcpServer getTcpServer() {
        return task.getTaskManager().getTcpServer();
    }

    private UdpServer getUdpServer() {
        return task.getTaskManager().getUdpServer();
    }

    private String peerMapKey(String ip, int port) {
        return NetUtils.convertIpPort(ip, port);
    }

    private String peerMapKey(Peer peer) {
        return peerMapKey(peer.getIp(), peer.getPort());
    }


    public Peer getPeer(String ip, int port) {
        return peerMap.get(peerMapKey(ip, port));
    }

    public List<Peer> getActivePeers() {
        return peerMap.values().stream()
                .filter(Peer::isConnecting)
                .toList();
    }

    public List<Peer> getPeers() {
        return peerMap.values().stream().toList();
    }

    public void newHave(int pieceIndex) {
        //广播通知其他peer
        batchOperation(peer -> {
            peer.writeAndFlush(new TorrentHaveMessage(peer, pieceIndex));
        });
    }

    public List<UtPexNode> getUtPexNodeList() {
        return peerMap.values().stream()
                .filter(Peer::isConnecting)
                .map(UtPexNode::new)
                .toList();

    }
}
