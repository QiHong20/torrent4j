package chokeInterested;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.event.PeerHandshakeSuccessEvent;
import com.torrent4j.manager.event.TorrentCompletedEvent;
import com.torrent4j.manager.event.TorrentDownloadSpeedEvent;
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

@Slf4j
public class ChokeInterestedTests {
    private static final int TEST_TIMEOUT_SECONDS = 15;
    private static final String TORRENT_PATH = "D://testTorrent.torrent"; // 建议放测试资源目录
    private static final File DOWNLOAD_DIR_BASE = new File("D://torrent4j");

    private TaskManager seed;
    private TaskManager peer;
    private TaskManager peerWait;
    private File downloadDir;
    private File downloadDir2;

    @BeforeEach
    void setup() {
        downloadDir = new File(DOWNLOAD_DIR_BASE, "peer_download");
        downloadDir.mkdirs();
        downloadDir2 = new File(DOWNLOAD_DIR_BASE, "peer_download2");
        downloadDir2.mkdirs();
    }

    @AfterEach
    void cleanup() {
        if (seed != null) seed.shutdown();
        if (peerWait != null) peerWait.shutdown();
        if (peer != null) peer.shutdown();
        // 可选：删除临时目录

        downloadDir.delete();
    }

    @Test
    void testPeerDownloadsFromTwoUtpSeedsReliably() throws InterruptedException {
        // === 启动两个 Seed (uTP 模式) ===
        int port1 = 30000;

        seed = new TaskManager(port1, TaskManagerConfig.defaultConfig().setEnableDht(false));
        configureSeed(seed);
        seed.download(new File(TORRENT_PATH), new File(DOWNLOAD_DIR_BASE, "seed"));


        // === 启动 Peer 并连接两个 Seed ===
        peer = new TaskManager(33333, TaskManagerConfig.defaultConfig().setEnableDht(false));
        configureSeed(peer);
        peer.setConnectionMode(ConnectionMode.UTP);

        peerWait = new TaskManager(33334, TaskManagerConfig.defaultConfig().setEnableDht(false));
        configureSeed(peerWait);
        peerWait.setConnectionMode(ConnectionMode.UTP);

        TorrentHandle peerTorrent = peer.download(new File(TORRENT_PATH), downloadDir);
        TorrentHandle peerWaitTorrent = peerWait.download(new File(TORRENT_PATH), downloadDir2);


        peerWaitTorrent.addAndConnectPeer("127.0.0.1", 33333);

        // === 等待关键事件 ===
        CountDownLatch handshakeLatch = new CountDownLatch(2); // 期望连上两个 seed
        CountDownLatch progressLatch = new CountDownLatch(1);  // 期望有下载进度
        CountDownLatch downloadDoneLatch = new CountDownLatch(2);  // 期望下载完成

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
            }
        });
        peerWait.addListener(event -> {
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
            }
        });

        Thread.sleep(5000);
        peerTorrent.addAndConnectPeer("127.0.0.1", port1);


        downloadDoneLatch.await(600, TimeUnit.SECONDS);
    }

    private void configureSeed(TaskManager taskManager) {
        taskManager.setConnectionMode(ConnectionMode.UTP);
        taskManager.uploadRateLimit(1024 * 1024);
        taskManager.getTaskManagerConfig().setEnableUtPex(false);
        taskManager.getTaskManagerConfig().setEnableLsd(false);
    }
}
