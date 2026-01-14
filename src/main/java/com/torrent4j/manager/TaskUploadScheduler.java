package com.torrent4j.manager;

import com.google.common.util.concurrent.RateLimiter;
import com.torrent4j.model.Peer;
import com.torrent4j.model.PendingPieceRequest;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 任务上传调度器
 */
@Slf4j
public class TaskUploadScheduler {
    private final Task task;

    /**
     * Guava 限速器
     */
    private final RateLimiter uploadLimiter;


    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Upload-Scheduler");
        t.setDaemon(true);
        return t;
    });

    private final AtomicBoolean scheduled = new AtomicBoolean(false);

    public TaskUploadScheduler(Task task) {
        this.task = task;
        this.uploadLimiter = RateLimiter.create(task.getUploadLimit()); // permits per second = bytes per second
        // 启动调度10ms 检查一次
        scheduler.scheduleAtFixedRate(this::drain, 0, 1000, TimeUnit.MILLISECONDS);
    }

    /**
     * 动态调整上传速度（例如用户修改设置）
     */
    public void setUploadLimit(double bytesPerSec) {
        uploadLimiter.setRate(bytesPerSec);
    }


    private void scheduleNow() {
        if (scheduled.compareAndSet(false, true)) {
            scheduler.execute(() -> {
                drain();
                scheduled.set(false);
            });
        }
    }

    /**
     * 核心调度：尝试发送尽可能多的 block
     */
    private void drain() {
        if (!scheduled.compareAndSet(false, true)) {
            return;
        }
        try {

            Random random = new Random();
            int id = random.nextInt();


            List<Peer> activeUnChokedPeers = new ArrayList<>(task.getTaskPeersManager().getActivePeers()
                    .stream()
                    //TODO 考虑并发时的npe问题
                    .filter(v -> !v.getMyPeerSessionInfo().getIsChoked())
                    .toList());

            activeUnChokedPeers.sort((a, b) -> {
                // 从对面下载的 指数移动平均（用于判断peer优先级
                double downloadSpeedA = a.getEwmaDownloadSpeed();
                // 从对面下载的 指数移动平均（用于判断peer优先级
                double downloadSpeedB = b.getEwmaDownloadSpeed();
                // 下载速度越快，优先级越高
                return Double.compare(downloadSpeedB, downloadSpeedA);
            });
            int activeUnChokedPeersSize = activeUnChokedPeers.size();
            if (activeUnChokedPeers.isEmpty()) {
                return;
            }
            int maxAmount = 0;
            //先判断有没有pending request
            if (activeUnChokedPeers.stream().noneMatch(v -> v.getPendingRequestCount() > 0)) {
                return;
            }

            while (true) {
                if (!isTryAcquire()) {
                    log.debug("上传限速器未获取到许可");
                    break;
                }

                if (maxAmount <= 0) {
                    maxAmount = activeUnChokedPeers.size();
                }
                boolean isFirst = true;
                int rest = 0;


                for (int i = 0; i < maxAmount; i++) {
                    Peer peer = activeUnChokedPeers.get(i);
                    if (!isFirst) {
                        if (!isTryAcquire()) {
                            log.debug("上传限速器未获取到许可");

                            return;
                        }
                    }

                    PendingPieceRequest pendingPieceRequest = peer.takePendingRequest();
                    if (pendingPieceRequest == null) {
                        continue;
                    }
                    peer.getPieceManager().uploadPieceBlockData(peer, pendingPieceRequest.getPieceIndex(), pendingPieceRequest.getBlockOffset(), pendingPieceRequest.getBlockLength());
//                    log.info("当前activeUnChokedPeersSize :{},id:{}", activeUnChokedPeersSize,id);
//                    log.debug("发送分片块至peer:{}: pieceIndex: {}, blockIndex: {}, blockLength: {}", peer.getIpPort(), pendingPieceRequest.getPieceIndex(), pendingPieceRequest.getBlockOffset() / (16 * 1024), pendingPieceRequest.getBlockLength());

                    isFirst = false;
                    rest += peer.getPendingRequestCount();

                }

                maxAmount--;
                if (rest <= 0) {
                    return;
                }
            }
        } finally {
            scheduled.set(false);
        }

    }

    private boolean isTryAcquire() {
        return uploadLimiter.tryAcquire(16 * 1024);
//        return true;
    }


}
