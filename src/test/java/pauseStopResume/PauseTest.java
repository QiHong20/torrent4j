package pauseStopResume;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.event.*;
import com.torrent4j.model.PeerInfo;
import com.torrent4j.model.TaskManagerConfig;
import com.torrent4j.model.TorrentHandle;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Slf4j
public class PauseTest {
    private static final int TEST_TIMEOUT_SECONDS = 15;
    private static final String TORRENT_PATH = "D://testTorrent.torrent"; // 建议放测试资源目录
    private static final File DOWNLOAD_DIR_BASE = new File("D://torrent4j");

    private TaskManager seed;
    private TaskManager peer;
    private File downloadDir;

    @BeforeEach
    void setup() {
        downloadDir = new File(DOWNLOAD_DIR_BASE, "peer_download");
        downloadDir.mkdirs();
    }

    @AfterEach
    void cleanup() {
        if (seed != null) seed.shutdown();
        if (peer != null) peer.shutdown();
        // 可选：删除临时目录

        downloadDir.delete();
    }

    @Test
    void testPauseResume() throws InterruptedException {
        // === 启动两个 Seed (uTP 模式) ===
        int port1 = 30000;

        seed = new TaskManager(port1, TaskManagerConfig.defaultConfig().setEnableDht(false));
        configureSeed(seed);
        seed.download(new File(TORRENT_PATH), new File(DOWNLOAD_DIR_BASE, "seed"));


        // === 启动 Peer 并连接两个 Seed ===
        peer = new TaskManager(33333, TaskManagerConfig.defaultConfig().setEnableDht(false));
        peer.setConnectionMode(ConnectionMode.UTP);
        TorrentHandle peerTorrent = peer.download(new File(TORRENT_PATH), downloadDir);

        peerTorrent.addAndConnectPeer("127.0.0.1", port1);

        // === 等待关键事件 ===
        CountDownLatch handshakeLatch = new CountDownLatch(1); // 期望连上两个 seed
        CountDownLatch progressLatch = new CountDownLatch(1);  // 期望有下载进度
        CountDownLatch downloadDoneLatch = new CountDownLatch(1);  // 期望下载完成

        CountDownLatch pauseLatch = new CountDownLatch(1);
        CountDownLatch resumeLatch = new CountDownLatch(1);

        AtomicInteger connectedPeers = new AtomicInteger(0);
        peer.addListener(event -> {
            if (event instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("Connected to peer: {}", peerHandshakeSuccessEvent.getPeer().getIpPort());
                connectedPeers.incrementAndGet();
                handshakeLatch.countDown();
            } else if (event instanceof TorrentDownloadSpeedEvent speedEvent) {
                if (speedEvent.getSpeed() > 0 && speedEvent.getDownloadPercent() > 0) {
                    log.info("Download progress: {}%, speed: {} KB/s",
                            speedEvent.getDownloadPercent(), speedEvent.getSpeed() / 1024.0);
                    progressLatch.countDown();
                }
            } else if (event instanceof TorrentCompletedEvent completedEvent) {
                List<PeerInfo> peers = completedEvent.getPeers();
                for (PeerInfo peerInfo : peers) {
                    log.info("Completed download from peer: {},download:{},upload:{}", peerInfo.getIpPort(), peerInfo.getDownload(), peerInfo.getUpload());
                }
                downloadDoneLatch.countDown();
            } else if (event instanceof TorrentPausedEvent pausedEvent) {
                pauseLatch.countDown();
            } else if (event instanceof TorrentResumedEvent resumedEvent) {
                resumeLatch.countDown();
            }
        });

        // 等待握手完成（最多 10 秒）
        boolean handshakesDone = handshakeLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(handshakesDone, "Peer should connect to both seeds within timeout");
        assertEquals(1, connectedPeers.get(), "Should have exactly 2 successful handshakes");

        // 等待有下载进度（最多 15 秒）
        boolean progressSeen = progressLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(progressSeen, "Peer should start downloading data from seeds");

        Thread.sleep(5000);
        log.debug("pause");
        peerTorrent.pause();
        Thread.sleep(5000);
        // 等待暂停完成（最多 15 秒）
        boolean pauseDone = pauseLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(pauseDone, "Peer should pause torrent within timeout");

        log.debug("resume");
        peerTorrent.resume();
        // 等待恢复完成（最多 15 秒）
        boolean resumeDone = resumeLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(resumeDone, "Peer should resume torrent within timeout");

        peerTorrent.getPeers().forEach(peer -> log.info("peer:{}", peer.getIpPort()));
        // 额外断言：确保 peer 当前连接数为 1
        assertEquals(1, peerTorrent.getPeers().size(), "Peer should maintain 1 active connections");


//        boolean await = downloadDoneLatch.await(120, TimeUnit.SECONDS);
//        assertTrue(await, "Peer should complete download within timeout");
    }

    private void configureSeed(TaskManager taskManager) {
//        taskManager.setConnectionMode(ConnectionMode.UTP);
        taskManager.uploadRateLimit(500 * 1024);
        taskManager.getTaskManagerConfig().setEnableUtPex(false);
        taskManager.getTaskManagerConfig().setEnableLsd(false);
    }
}
