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

import static org.junit.jupiter.api.Assertions.assertTrue;

@Slf4j
public class StopTest {
    private static final int TEST_TIMEOUT_SECONDS = 15;
    private static final String TORRENT_PATH = "D://testTorrent.torrent"; // 建议放测试资源目录
    private static final File DOWNLOAD_DIR_BASE = new File("D://torrent4j");
    // === 启动两个 Seed (uTP 模式) ===
    private static final int seedPort = 30000;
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
    void testStartStopStart() throws InterruptedException {
        seed();
        peer();
    }

    @Test
    public void peer() throws InterruptedException {
        // === 启动 Peer 并连接两个 Seed ===
        peer = new TaskManager(33333, TaskManagerConfig.defaultConfig().setEnableDht(false));
        peer.setConnectionMode(ConnectionMode.UTP);


        // === 等待关键事件 ===
        CountDownLatch handshakeLatch = new CountDownLatch(1); // 期望连上两个 seed
        CountDownLatch progressLatch = new CountDownLatch(1);  // 期望有下载进度
        CountDownLatch downloadDoneLatch = new CountDownLatch(1);  // 期望下载完成

        CountDownLatch startLatch = new CountDownLatch(2);
        CountDownLatch stopLatch = new CountDownLatch(1);

        peer.addListener(event -> {
            if (event instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("Connected to peer: {}", peerHandshakeSuccessEvent.getPeer().getIpPort());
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
            } else if (event instanceof TorrentStartEvent startEvent) {
                startLatch.countDown();
            } else if (event instanceof TorrentStoppedEvent stoppedEvent) {
                stopLatch.countDown();
            }
        });

        TorrentHandle peerTorrent = peer.download(new File(TORRENT_PATH), downloadDir);

        peerTorrent.addAndConnectPeer("127.0.0.1", seedPort);

        // 等待握手完成（最多 10 秒）
        boolean handshakesDone = handshakeLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(handshakesDone, "Peer should connect to both seeds within timeout");

        // 等待有下载进度（最多 15 秒）
        boolean progressSeen = progressLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(progressSeen, "Peer should start downloading data from seeds");

        Thread.sleep(5000);
        log.debug("stop");
        peerTorrent.stop();
        // 等待暂停完成（最多 15 秒）
        boolean pauseDone = stopLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(pauseDone, "Peer should pause torrent within timeout");
        Thread.sleep(5000);

        log.debug("start");
        peerTorrent.start();
        // 等待恢复完成（最多 15 秒）
        boolean startDone = startLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(startDone, "Peer should resume torrent within timeout");

        downloadDoneLatch.await(120, TimeUnit.SECONDS);
    }

    @Test
    public void seed() {
        seed = new TaskManager(seedPort, TaskManagerConfig.defaultConfig().setEnableDht(false));
        configureSeed(seed);
        seed.download(new File(TORRENT_PATH), new File(DOWNLOAD_DIR_BASE, "seed"));
    }

    private void configureSeed(TaskManager taskManager) {
//        taskManager.setConnectionMode(ConnectionMode.UTP);
        taskManager.uploadRateLimit(500 * 1024);
        taskManager.getTaskManagerConfig().setEnableUtPex(false);
        taskManager.getTaskManagerConfig().setEnableLsd(false);
    }
}
