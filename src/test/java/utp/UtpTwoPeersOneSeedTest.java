package utp;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.event.PeerHandshakeSuccessEvent;
import com.torrent4j.manager.event.TorrentCompletedEvent;
import com.torrent4j.manager.event.TorrentDownloadSpeedEvent;
import com.torrent4j.model.PeerInfo;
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
public class UtpTwoPeersOneSeedTest {
    private static final int TEST_TIMEOUT_SECONDS = 15;
    private static final String TORRENT_PATH = "D://testTorrent.torrent"; // 建议放测试资源目录
    private static final File DOWNLOAD_DIR_BASE = new File("D://torrent4j");

    private TaskManager seed;
    private TaskManager peer2;
    private TaskManager peer1;
    private File downloadDir1;
    private File downloadDir2;

    @BeforeEach
    void setup() {
        downloadDir2 = new File(DOWNLOAD_DIR_BASE, "peer_download1");
        downloadDir2.mkdirs();
        downloadDir1 = new File(DOWNLOAD_DIR_BASE, "peer_download2");
        downloadDir2.mkdirs();
    }

    @AfterEach
    void cleanup() {
        if (seed != null) seed.shutdown();
        if (peer1 != null) peer1.shutdown();
        if (peer2 != null) peer2.shutdown();
        // 可选：删除临时目录

        downloadDir1.delete();
        downloadDir2.delete();
    }

    @Test
    void testPeerDownloadsFromTwoUtpSeedsReliably() throws InterruptedException {
        // === 启动两个 Seed (uTP 模式) ===
        int port1 = 30000;

        seed = new TaskManager(port1, false);
        configure(seed);
        seed.download(new File(TORRENT_PATH), new File(DOWNLOAD_DIR_BASE, "seed"));


        // === 启动 两个Peer 并连接一个 Seed ===
        peer1 = new TaskManager(33333, false);
        configure(peer1);
        TorrentHandle peerTorrent1 = peer1.download(new File(TORRENT_PATH), downloadDir1);

        peer2 = new TaskManager(33334, false);
        configure(peer2);
        TorrentHandle peerTorrent2 = peer2.download(new File(TORRENT_PATH), downloadDir2);

        peerTorrent1.addAndConnectPeer("127.0.0.1", port1);
        peerTorrent2.addAndConnectPeer("127.0.0.1", port1);

        // === 等待关键事件 ===
        CountDownLatch handshakeLatch = new CountDownLatch(2); // 期望连上两个 seed
        CountDownLatch download1Latch = new CountDownLatch(1);  // 期望有下载进度
        CountDownLatch download2Latch = new CountDownLatch(1);  // 期望有下载进度


        AtomicInteger connectedPeers = new AtomicInteger(0);
        seed.addListener(event -> {
            if (event instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("Connected to peer: {}", peerHandshakeSuccessEvent.getPeer().getIpPort());
                connectedPeers.incrementAndGet();
                handshakeLatch.countDown();
            }
        });

        peer1.addListener(event -> {
            if (event instanceof TorrentCompletedEvent completedEvent) {
                List<PeerInfo> peers = completedEvent.getPeers();
                for (PeerInfo peerInfo : peers) {
                    log.info("Completed download from peer: {},download:{},upload:{}", peerInfo.getIpPort(), peerInfo.getDownload(), peerInfo.getUpload());
                }
                download1Latch.countDown();
            } else if (event instanceof TorrentDownloadSpeedEvent speedEvent) {
                if (speedEvent.getSpeed() > 0 && speedEvent.getDownloadPercent() > 0) {
                    log.info("peer1 Download progress: {}%, speed: {} KB/s",
                            speedEvent.getDownloadPercent(), speedEvent.getSpeed() / 1024.0);
//                    progressLatch.countDown();
                }
            }
        });

        peer2.addListener(event -> {
            if (event instanceof TorrentCompletedEvent completedEvent) {
                List<PeerInfo> peers = completedEvent.getPeers();
                for (PeerInfo peerInfo : peers) {
                    log.info("Completed download from peer: {},download:{},upload:{}", peerInfo.getIpPort(), peerInfo.getDownload(), peerInfo.getUpload());
                }
                download2Latch.countDown();
            } else if (event instanceof TorrentDownloadSpeedEvent speedEvent) {
                if (speedEvent.getSpeed() > 0 && speedEvent.getDownloadPercent() > 0) {
                    log.info("peer2 Download progress: {}%, speed: {} KB/s",
                            speedEvent.getDownloadPercent(), speedEvent.getSpeed() / 1024.0);
//                    progressLatch.countDown();
                }
            }
        });

        // 等待握手完成（最多 10 秒）
        boolean handshakesDone = handshakeLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(handshakesDone, "Peer should connect to both seeds within timeout");
        assertEquals(2, connectedPeers.get(), "Should have exactly 2 successful handshakes");


        // 等待下载完成（最多 15 秒）
        boolean download1Complete = download1Latch.await(120, TimeUnit.SECONDS);
        assertTrue(download1Complete, "Peer1 should complete download within timeout");

        boolean download2Complete = download2Latch.await(120, TimeUnit.SECONDS);
        assertTrue(download2Complete, "Peer2 should complete download within timeout");


    }

    private void configure(TaskManager taskManager) {
        taskManager.setConnectionMode(ConnectionMode.UTP);
        taskManager.uploadRateLimit(500 * 1024);
        taskManager.getTaskManagerConfig().setEnableUtPex(false);
        taskManager.getTaskManagerConfig().setEnableLsd(false);
    }
}
