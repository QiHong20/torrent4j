package utPex;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 *
 * 两个download Peer  一个Seed peer,
 * 全部关闭dht ，lsd
 * DownloadA Peer 连接 Seed Peer,下载十秒后，Download B 连接 Download A, 通过DownloadA 返回的utPex消息， downloadB连接至seed peer
 */
@Slf4j
public class UtPexTest {
    private static final int TEST_TIMEOUT_SECONDS = 15;
    private static final String TORRENT_PATH = "D://testTorrent.torrent"; // 建议放测试资源目录
    private static final File DOWNLOAD_DIR_BASE = new File("D://torrent4j");

    private TaskManager seed1;
    private TaskManager peer1;
    private TaskManager peer2;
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
        if (seed1 != null) seed1.shutdown();
        if (peer1 != null) peer1.shutdown();
        if (peer2 != null) peer2.shutdown();
        // 可选：删除临时目录

        downloadDir.delete();
        downloadDir2.delete();
    }

    @Test
    void test() throws InterruptedException {
        int seedPort = 30000;
        int download1Port = 33333;
        int download2Port = 33334;

        seed1 = new TaskManager(seedPort, TaskManagerConfig.defaultConfig().setEnableDht(false));
        configureSeed(seed1);
        seed1.download(new File(TORRENT_PATH), new File(DOWNLOAD_DIR_BASE, "seed"));


        // === 启动 Peer 并连接两个 Seed ===
        peer1 = new TaskManager(download1Port, TaskManagerConfig.defaultConfig().setEnableDht(false));
        peer2 = new TaskManager(download2Port, TaskManagerConfig.defaultConfig().setEnableDht(false));
        TorrentHandle peer1Torrent = peer1.download(new File(TORRENT_PATH), downloadDir);
        TorrentHandle peer2Torrent = peer2.download(new File(TORRENT_PATH), downloadDir2);


        // === 等待关键事件 ===
        CountDownLatch handshakeLatch = new CountDownLatch(2); // 期望连上两个 seed
        CountDownLatch progressLatch = new CountDownLatch(1);  // 期望有下载进度
        CountDownLatch downloadDoneLatch = new CountDownLatch(1);  // 期望下载完成

        AtomicInteger connectedPeers = new AtomicInteger(0);
        peer2.addListener(event -> {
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

        peer1Torrent.addAndConnectPeer("127.0.0.1", seedPort);

        Thread.sleep(10 * 1000);
        peer2Torrent.addAndConnectPeer("127.0.0.1", download1Port);


        // 等待握手完成（最多 10 秒）
        boolean handshakesDone = handshakeLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(handshakesDone, "Peer should connect to both seeds within timeout");
        assertEquals(2, connectedPeers.get(), "Should have exactly 2 successful handshakes");

        // 等待有下载进度（最多 15 秒）
        boolean progressSeen = progressLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(progressSeen, "Peer should start downloading data from seeds");

        // 额外断言：确保 peer 当前连接数为 2
        assertEquals(2, peer1Torrent.getPeers().size(), "Peer should maintain 2 active connections");


        downloadDoneLatch.await(120, TimeUnit.SECONDS);
    }

    private void configureSeed(TaskManager taskManager) {
        taskManager.uploadRateLimit(1024 * 1024);
        taskManager.getTaskManagerConfig().setEnableUtPex(true);
        taskManager.getTaskManagerConfig().setEnableLsd(false);
    }
}
