package com.torrent4j.manager;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PendingPeer;
import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.PiecePriority;
import com.torrent4j.enums.TaskState;
import com.torrent4j.manager.taskevent.TorrentDownloadSpeedEvent;
import com.torrent4j.manager.taskevent.TorrentEventData;
import com.torrent4j.manager.taskevent.TorrentListener;
import com.torrent4j.manager.taskevent.TorrentUploadSpeedEvent;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.TaskConfig;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import com.torrent4j.utils.SlidingWindowSpeedCalculator;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 任务实体
 */
@Slf4j
public class Task {
    /**
     * TODO
     */
    @Getter
    @Setter
    private TaskConfig taskConfig;
    private TaskState state = TaskState.STOP;

    @Getter
    private final String infoHash;
    /**
     * 元数据
     */
    @Getter
    @Setter
    private MetadataInfo metadataInfo;
    /**
     * piece 管理器
     */
    @Getter
    private final PieceManager pieceManager;

    private final SlidingWindowSpeedCalculator downloadSpeedCalculator = new SlidingWindowSpeedCalculator(2000, 100);
    private final SlidingWindowSpeedCalculator uploadSpeedCalculator = new SlidingWindowSpeedCalculator(2000, 100);

    /**
     * 元数据管理器
     */
    @Getter
    private final MetadataPieceManager metadataPieceManager;

    @Getter
    private final TaskPeersManager taskPeersManager;

    @Setter
    @Getter
    private TaskManager taskManager;

    /**
     * 连接模式
     */
    @Setter
    @Getter
    private ConnectionMode connectionMode = ConnectionMode.UTP_TCP;

    //TODO 失效情况
    private AtomicBoolean isValid = new AtomicBoolean(true);
    /**
     * 单线程池 用于查找peer
     */
    private final ExecutorService queryPeerExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService foundPeerExecutor = Executors.newSingleThreadExecutor();


    /**
     * 监听器
     */
    private static final CopyOnWriteArrayList<TorrentListener> listeners = new CopyOnWriteArrayList<>();

    // 固定大小多线程池（核心线程=最大线程=EVENT_THREAD_COUNT，队列容量1000）
    private static final ExecutorService eventExecutor = Executors.newFixedThreadPool(
            4,
            r -> {
                Thread thread = new Thread(r);
                thread.setName("torrent-event-dispatcher-" + thread.getId());
                thread.setDaemon(true); // 守护线程，不阻塞程序退出
                thread.setPriority(Thread.NORM_PRIORITY - 1); // 降低线程优先级，避免抢占下载核心线程的CPU
                return thread;
            }
    );


    public Task(TaskManager taskManager, String infoHash, File savePath) {
        this.taskManager = taskManager;
        this.metadataPieceManager = new MetadataPieceManager(this, infoHash, new File(savePath, infoHash + ".torrent"));
        this.infoHash = infoHash.toUpperCase();
        this.pieceManager = new PieceManager(this, infoHash, savePath);
        this.taskPeersManager = new TaskPeersManager(this);
    }


    public Task(TaskManager taskManager, File torrentFile, File savePath) {
        this(taskManager, new MetadataInfo(torrentFile), savePath);
    }

    public Task(TaskManager taskManager, MetadataInfo metadataInfo, File savePath) {
        this.metadataInfo = metadataInfo;
        this.infoHash = this.metadataInfo.getInfoHashHex().toUpperCase();
        this.metadataPieceManager = new MetadataPieceManager(this, infoHash, new File(savePath, infoHash + ".torrent"));
        this.pieceManager = new PieceManager(this, infoHash, savePath);
        this.pieceManager.init();
        this.taskManager = taskManager;
        this.taskPeersManager = new TaskPeersManager(this);

    }

    public boolean havePiece(int pieceIndex) {
        return getPieceManager().getHavePieces().get(pieceIndex);
    }

    public byte[] getInfoHashBytes() {
        return ByteUtils.hex2Bytes(infoHash);
    }

    public void addListener(TorrentListener listener) {
        listeners.add(listener);
    }

    public void removeListener(TorrentListener listener) {
        listeners.remove(listener);
    }

    /**
     * 通知又下载多少数据
     *
     * @param dataLength 数据长度
     */
    public void emitDownloadData(long dataLength) {
        eventExecutor.submit(() -> {
            downloadSpeedCalculator.addRecord(dataLength);
            if (downloadSpeedCalculator.needCalc()) {
                for (TorrentListener listener : listeners) {
                    try {
                        listener.onTaskEvent(new TorrentDownloadSpeedEvent(this, downloadSpeedCalculator.getCurrentSpeed(), this.pieceManager.getDownloadedLength().get(), this.metadataInfo.getTotalLength()));
                    } catch (Exception e) {
                        log.error("emitDownloadData error is ", e);
                    }
                }
            }
        });
    }

    /**
     * 通知又上传了多少数据
     *
     * @param dataLength 数据长度
     */
    public void emitUploadData(long dataLength) {
        eventExecutor.submit(() -> {
            uploadSpeedCalculator.addRecord(dataLength);
            if (uploadSpeedCalculator.needCalc()) {
                for (TorrentListener listener : listeners) {
                    try {
                        listener.onTaskEvent(new TorrentUploadSpeedEvent(this, uploadSpeedCalculator.getCurrentSpeed(), this.pieceManager.getUploadedLength().get()));
                    } catch (Exception e) {
                        log.error("emitUploadData error is ", e);
                    }
                }
            }
        });

    }

    /**
     * 推送事件，一般由内部触发
     *
     * @param torrentEventData 事件
     */
    public void emitEvent(TorrentEventData torrentEventData) {
        eventExecutor.submit(() -> {
            for (TorrentListener listener : listeners) {
                listener.onTaskEvent(torrentEventData);
            }
        });
    }


    /**
     * 启动查找peer
     */
    private void startFindPeer() {
        queryPeerExecutor.submit(() -> {
            while (true) {
                try {
                    if (isPaused()) {
                        Thread.sleep(5000);
                        continue;
                    }
                    if (isStopped()) {
                        break;
                    }
                    if (!getTaskManager().getDhtManager().isRunning()) {
                        continue;
                    }
                    taskManager.getDhtManager().queryPeers(infoHash);
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    break;
                }
            }
        });
        foundPeerExecutor.submit(() -> {
            while (true) {
                try {
                    if (isPaused()) {
                        Thread.sleep(5000);
                        continue;
                    }
                    if (isStopped()) {
                        break;
                    }
                    PendingPeer pendingPeer = taskManager.getDhtManager().getFilePeersQueue(infoHash).take();
                    taskPeersManager.connectToPeer(pendingPeer);
                } catch (InterruptedException e) {
                    break;
                }
            }
        });
    }

    /**
     * 获取当前下载进度
     */
    public Double getDownloadRate() {
        return (double) (this.pieceManager.getDownloadedLength().get() / this.metadataInfo.getTotalLength());
    }

    /**
     * 当前是否允许连接 （判断是否是暂停状态等
     */
    public boolean canConnect() {
        //TODO
        return true;
    }

    /**
     * 添加一个peer,挂载对象
     */
    public void addPeer(Peer peer) {
        taskPeersManager.addPeer(peer);
        // 注入 pieceManager
        peer.setPieceManager(this.getPieceManager());
        // 注入 metadataPieceManager
        peer.setMetadataPieceManager(this.getMetadataPieceManager());
    }

    public void connectToPeer(PendingPeer pendingPeer) {
        this.getTaskPeersManager().connectToPeer(pendingPeer);
    }

    public Peer getPeer(String ip, int port) {
        return this.getTaskPeersManager().getPeer(ip, port);
    }

    public Peer getPeer(String ipPort) {
        NetUtils.IpPort ipPortEntity = NetUtils.convertIpPort(ipPort);

        return getPeer(ipPortEntity.getIp(), ipPortEntity.getPort());
    }


    public boolean isValid() {
        return isValid.get();
    }

    public void piecePriority(int pieceIndex, PiecePriority priority) {
        pieceManager.piecePriority(pieceIndex, priority);
    }

    public void start() {
        state = TaskState.RUNNING;
        startFindPeer();
    }

    /**
     * 停止每个 peer 连接（断开所有连接）
     */
    public void stop() {
        this.state = TaskState.STOP;
        taskPeersManager.stop();
    }


    /**
     * 暂停任务（停止所有网络活动，但保持状态）
     */
    public void pause() {
        this.state = TaskState.PAUSE;
        taskPeersManager.pause();
    }

    /**
     * 恢复任务（恢复所有网络活动）
     */
    public void resume() {
        this.state = TaskState.RUNNING;
        taskPeersManager.resume();
    }

    public boolean isPaused() {
        return state == TaskState.PAUSE;
    }

    public boolean isStopped() {
        return state == TaskState.STOP;
    }

}
