package com.torrent4j.manager;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.PiecePriority;
import com.torrent4j.enums.TaskState;
import com.torrent4j.manager.event.*;
import com.torrent4j.model.*;
import com.torrent4j.utils.BucketSpeedCalculator;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;

import java.io.File;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

/**
 * 任务实体
 */
@Slf4j
public class Task {

    @Getter
    private final TaskConfig taskConfig;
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
    /**
     * 已经announce的tracker
     */
    private Map<String, TaskTracker> announceTrackers = new ConcurrentHashMap<>();

    private final BucketSpeedCalculator downloadSpeedCalculator = new BucketSpeedCalculator(5000, 50);
    private final BucketSpeedCalculator uploadSpeedCalculator = new BucketSpeedCalculator(5000, 50);

    /**
     * 元数据管理器
     */
    @Getter
    private final MetadataPieceManager metadataPieceManager;

    @Getter
    private final TaskPeersManager taskPeersManager;


    private final TaskUploadScheduler taskUploadScheduler;

    @Setter
    @Getter
    private TaskManager taskManager;

    /**
     * 连接模式
     */
    @Setter
    @Getter
    private ConnectionMode connectionMode = ConnectionMode.UTP_TCP;



    /**
     * 单线程池 用于查找peer
     */
    private final ExecutorService queryPeerExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService foundPeerExecutor = Executors.newSingleThreadExecutor();

    // 固定大小多线程池（核心线程=最大线程=EVENT_THREAD_COUNT，队列容量1000）
    private final ExecutorService eventExecutor = Executors.newFixedThreadPool(
            4,
            r -> {
                Thread thread = new Thread(r);
                thread.setName("torrent-event-dispatcher-" + thread.getId());
                thread.setDaemon(true); // 守护线程，不阻塞程序退出
                thread.setPriority(Thread.NORM_PRIORITY - 1); // 降低线程优先级，避免抢占下载核心线程的CPU
                return thread;
            }
    );


    @Getter
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor();


    public Task(TaskManager taskManager, String infoHash, File savePath, TaskConfig taskConfig) {
        this.taskManager = taskManager;
        this.metadataPieceManager = new MetadataPieceManager(this, infoHash, new File(savePath, infoHash + ".torrent"));
        this.infoHash = infoHash.toLowerCase();
        this.pieceManager = new PieceManager(this, infoHash, savePath);
        this.taskPeersManager = new TaskPeersManager(this);
        taskUploadScheduler = new TaskUploadScheduler(this);
        this.taskConfig = taskConfig;
    }

    public Task(TaskManager taskManager, String infoHash, File savePath) {
        this(taskManager, infoHash, savePath, new TaskConfig());
    }


    public Task(TaskManager taskManager, File torrentFile, File savePath, TaskConfig taskConfig) {
        this(taskManager, new MetadataInfo(torrentFile), savePath, taskConfig);

    }

    public Task(TaskManager taskManager, File torrentFile, File savePath) {
        this(taskManager, new MetadataInfo(torrentFile), savePath, new TaskConfig());
    }

    public Task(TaskManager taskManager, MetadataInfo metadataInfo, File savePath, TaskConfig taskConfig) {
        this.metadataInfo = metadataInfo;
        this.metadataInfo.setDefaultFilePriority(taskConfig.getDefaultFilePriority());
        this.metadataInfo.setFilePriorities(taskConfig.getFilePriorities());
        this.infoHash = this.metadataInfo.getInfoHashHex().toLowerCase();
        this.metadataPieceManager = new MetadataPieceManager(this, infoHash, new File(savePath, infoHash + ".torrent"));
        this.pieceManager = new PieceManager(this, infoHash, savePath);
        this.taskManager = taskManager;
        this.taskPeersManager = new TaskPeersManager(this);
        taskUploadScheduler = new TaskUploadScheduler(this);
        this.taskConfig = taskConfig;


    }

    public Task(TaskManager taskManager, MetadataInfo metadataInfo, File savePath) {
        this(taskManager, metadataInfo, savePath, new TaskConfig());
    }

    public long getDownload() {
        return pieceManager.getDownloadedLength().get();
    }

    public long getUpload() {
        return pieceManager.getUploadedLength().get();
    }

    public boolean havePiece(int pieceIndex) {
        return getPieceManager().getHavePieces().get(pieceIndex);
    }

    public byte[] getInfoHashBytes() {
        return ByteUtils.hex2Bytes(infoHash);
    }


    /**
     * 通知又下载多少数据
     *
     * @param dataLength 数据长度
     */
    public void emitDownloadData(long dataLength) {
        eventExecutor.submit(() -> {
            downloadSpeedCalculator.addRecord(dataLength);
//            log.info("port:{} emitDownloadData: speed: {}KB/s", taskManager.getPort(), downloadSpeedCalculator.getCurrentSpeed() / 1024);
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
//            log.info("port:{} emitUploadData: speed: {}KB/s", taskManager.getPort(), downloadSpeedCalculator.getCurrentSpeed() / 1024);
        });
    }

    public void scheduleNow() {
        taskUploadScheduler.scheduleNow();
    }

    public long getDownloadSpeed() {
        return downloadSpeedCalculator.getCurrentSpeed();
    }

    public long getUploadSpeed() {
        return uploadSpeedCalculator.getCurrentSpeed();
    }


    /**
     * 推送事件，一般由内部触发
     *
     * @param torrentEventData 事件
     */
    public void emitEvent(TorrentEvent torrentEventData) {

        taskManager.emitEvent(torrentEventData);

    }


    /**
     * 启动查找peer
     */
    private void startFindPeer() {
        queryPeerExecutor.submit(() -> {
            while (true) {
                try {
                    //暂停则等待下一次
                    if (isPaused()) {
                        Thread.sleep(5000);
                        continue;
                    }
                    //停止则直接退出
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
     * 获取当前下载进度 (已完成piece数量/总piece数量)
     */
    public Double getDownloadPercent() {
        if (this.pieceManager.getHavePieces() == null) {
            return 0.0d;
        }
        if (this.getPieceManager().getNeedDownloadLength() <= 0) {
            return 0.0d;
        }

        return (double) this.getDownload() / this.getPieceManager().getNeedDownloadLength();
//        return this.pieceManager.getHavePieces().cardinality() / (double) this.pieceManager.getNeedDownloadPieceCount();
    }


    /**
     * 当前是否允许连接 （判断是否是暂停状态等
     */
    public boolean canConnect() {
        if (this.state == TaskState.STOP) {
            return false;
        }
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



    public void piecePriority(int pieceIndex, PiecePriority priority) {
        pieceManager.piecePriority(pieceIndex, priority);
    }

    public void start() {
        state = TaskState.RUNNING;
        this.emitEvent(new TorrentStartEvent(this));
        pieceManager.init();
        startFindPeer();
        //发送lsd消息 https://www.bittorrent.org/beps/bep_0014.html

        taskManager.getUdpServer().sendLsdMessage(infoHash);
    }

    /**
     * 停止每个 peer 连接（断开所有连接）<br>
     * 同时resumeData
     */
    public void stop() {
        if (!getTaskConfig().isOnlyFetchMagnet()) {
            pieceManager.saveResumeDataNow();
        }
        this.state = TaskState.STOP;
        taskPeersManager.stop();
        if (metadataInfo != null) {
            for (TorrentFile file : metadataInfo.getFiles()) {
                file.releaseRaf();
            }
        }
        this.emitEvent(new TorrentStoppedEvent(this));
    }

    public void shutdown() {
        stop();
        foundPeerExecutor.shutdown();
        queryPeerExecutor.shutdown();
    }


    /**
     * 暂停任务（停止所有网络活动，但保持状态）
     */
    public void pause() {
        if (this.state == TaskState.PAUSE) {
            return;
        }
        if (!getTaskConfig().isOnlyFetchMagnet()) {
            pieceManager.saveResumeDataNow();
        }

        this.state = TaskState.PAUSE;
        taskPeersManager.pause();
        this.emitEvent(new TorrentPausedEvent(this));
    }

    /**
     * 恢复任务（恢复所有网络活动）
     */
    public void resume() {
        if (this.state != TaskState.PAUSE) {
            return;
        }
        this.state = TaskState.RUNNING;
        taskPeersManager.resume();
        this.emitEvent(new TorrentResumedEvent(this));
        taskManager.getUdpServer().sendLsdMessage(infoHash);
    }

    public boolean isPaused() {
        return state == TaskState.PAUSE;
    }

    public boolean isRunning() {
        return state == TaskState.RUNNING;
    }

    public boolean isStopped() {
        return state == TaskState.STOP;
    }

    public String name() {
        if (metadataInfo != null) {
            return metadataInfo.name();
        } else {
            return infoHash;
        }
    }


    public void saveResumeData() {
        pieceManager.saveResumeData();
    }

    public File getResumeFile() {
        String resumeFileName = infoHash + "_" + DigestUtils.md5Hex(pieceManager.getSavePath() != null ? pieceManager.getSavePath().getPath() : "");
        return new File(taskManager.getTaskCachePath(), resumeFileName + ".resume");
    }

    public File getCachePath() {
        return taskManager.getTaskCachePath();
    }

    /**
     * 获取剩余字节数
     */
    public long getLeft() {
        return pieceManager.getLeft();
    }

    public boolean haveTracker(Tracker tracker) {
        return announceTrackers.containsKey(tracker.getAddress());
    }

    public TaskTracker getTaskTracker(Tracker tracker) {
        return announceTrackers.get(tracker.getAddress());
    }

    public void addTracker(Tracker tracker) {
        announceTrackers.put(tracker.getAddress(), new TaskTracker(tracker, this));
    }

    public void updateTrackerInterval(Tracker tracker, Integer interval, Integer minInterval, Integer complete, Integer incomplete) {
        TaskTracker taskTracker = announceTrackers.get(tracker.getAddress());
        if (taskTracker == null) {
            return;
        }
        taskTracker.setInterval(interval);
        taskTracker.setMinInterval(minInterval);
        taskTracker.setComplete(complete);
        taskTracker.setIncomplete(incomplete);
        taskTracker.setLastReceiveTime(System.currentTimeMillis());
    }

    public boolean canAnnounce(Tracker tracker) {
        TaskTracker taskTracker = getTaskTracker(tracker);
        if (taskTracker == null) {
            return true;
        }
        long lastSendTime = taskTracker.getLastSendTime();
        long interval = taskTracker.getInterval();
        long now = System.currentTimeMillis();
        if (now - lastSendTime < interval) {
            return false;
        }
        return true;
    }


    public long getUploadLimit() {
        //TODO 获取上传限速 待优化(多个任务时，需要在taskManager中添加一个令牌桶
        long maxUploadLimit = taskManager.getMaxUploadLimit();
        if (maxUploadLimit < 0) {
            return Long.MAX_VALUE;
        }
        return maxUploadLimit;
    }

    public void setUploadLimit(long uploadLimit) {
        taskUploadScheduler.setUploadLimit(uploadLimit);
    }

    /**
     * 总文件下载数（下载的文件总和）<br>
     */
    public long getDownloadByFile() {
        return metadataInfo.getFiles().stream()
                .mapToLong(TorrentFile::getWrittenBytes)
                .sum();
    }

    public boolean isVerifying() {
        return !pieceManager.isVerified();
    }
}
