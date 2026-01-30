package utp;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.event.PeerHandshakeSuccessEvent;
import com.torrent4j.manager.event.TorrentCheckedEvent;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Slf4j
public class UtpMultiSeedsOnePeerTest {
    private static final int TEST_TIMEOUT_SECONDS = 15;
    private static final String TORRENT_PATH = "D://testTorrent.torrent"; // 建议放测试资源目录
    private static final File DOWNLOAD_DIR_BASE = new File("D://torrent4j");


    private List<TaskManager> seedList = new ArrayList<>();
    private TaskManager peer;
    private File downloadDir;

    @BeforeEach
    void setup() {
        downloadDir = new File(DOWNLOAD_DIR_BASE, "peer_download");
        downloadDir.mkdirs();
    }

    @AfterEach
    void cleanup() {
        for (TaskManager seed : seedList) {

            seed.shutdown();
        }
        if (peer != null) peer.shutdown();
        // 可选：删除临时目录

        downloadDir.delete();
    }

    @Test
    void testPeerDownloadsFromMultiUtpSeedsReliably() throws InterruptedException {
        // === 启动两个 Seed (uTP 模式) ===
        int seedBasePort = 30000;


        int seedAmount = 5;


        for (int i = 0; i < seedAmount; i++) {
            TaskManager seed = new TaskManager(seedBasePort + i, TaskManagerConfig.defaultConfig().setEnableDht(false));
            int ii = i;
            seed.addListener(event -> {
                if (event instanceof TorrentCheckedEvent checkedEvent) {
                    log.info("Seed {} checked,", ii);
                }
            });
            configureSeed(seed);
            seedList.add(seed);
            seed.download(new File(TORRENT_PATH), new File(DOWNLOAD_DIR_BASE, "seed"));
        }


        // === 启动 Peer 并连接两个 Seed ===
        peer = new TaskManager(33333, TaskManagerConfig.defaultConfig().setEnableDht(false));
        peer.setConnectionMode(ConnectionMode.UTP);
        TorrentHandle peerTorrent = peer.download(new File(TORRENT_PATH), downloadDir);

        for (int i = 0; i < seedAmount; i++) {
            peerTorrent.addAndConnectPeer("127.0.0.1", seedBasePort + i);
        }

        // === 等待关键事件 ===
        CountDownLatch handshakeLatch = new CountDownLatch(seedAmount); // 期望连上两个 seed
        CountDownLatch progressLatch = new CountDownLatch(1);  // 期望有下载进度
        CountDownLatch downloadDoneLatch = new CountDownLatch(1);  // 期望下载完成

        AtomicInteger connectedPeers = new AtomicInteger(0);
        peer.addListener(event -> {
            if (event instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("Connected to peer: {}", peerHandshakeSuccessEvent.getPeer().getIpPort());
                connectedPeers.incrementAndGet();
                handshakeLatch.countDown();
            } else if (event instanceof TorrentDownloadSpeedEvent speedEvent) {
                log.info("Download progress: {}%, 下载速度: {} KB/s",
                            speedEvent.getDownloadPercent(), speedEvent.getSpeed() / 1024.0);
                    progressLatch.countDown();
            } else if (event instanceof TorrentCompletedEvent completedEvent) {
                List<PeerInfo> peers = completedEvent.getPeers();
                for (PeerInfo peerInfo : peers) {
                    log.info("Completed download from peer: {},download:{},upload:{}", peerInfo.getIpPort(), peerInfo.getDownload(), peerInfo.getUpload());
                }
                downloadDoneLatch.countDown();
            }
        });

        // 等待握手完成（最多 10 秒）
        boolean handshakesDone = handshakeLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(handshakesDone, "Peer should connect to both seeds within timeout");
        assertEquals(seedAmount, connectedPeers.get(), "Should have exactly 2 successful handshakes");

//        // 等待有下载进度（最多 15 秒）
//        boolean progressSeen = progressLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
//        assertTrue(progressSeen, "Peer should start downloading data from seeds");

        // 额外断言：确保 peer 当前连接数为 2
        assertEquals(seedAmount, peerTorrent.getPeers().size(), "Peer should maintain 2 active connections");


        boolean await = downloadDoneLatch.await(120, TimeUnit.SECONDS);
        assertTrue(await, "Peer should complete download within timeout");
    }

    private void configureSeed(TaskManager taskManager) {
        taskManager.setConnectionMode(ConnectionMode.UTP);
        taskManager.uploadRateLimit(100 * 1024);
        taskManager.getTaskManagerConfig().setEnableUtPex(false);
        taskManager.getTaskManagerConfig().setEnableLsd(false);
    }
}
