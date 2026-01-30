package utp;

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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Slf4j
public class UtpMultiPeersOneSeedTest {
    private static final int TEST_TIMEOUT_SECONDS = 15;
    private static final String TORRENT_PATH = "D://testTorrent.torrent"; // 建议放测试资源目录
    private static final File DOWNLOAD_DIR_BASE = new File("D://torrent4j");

    private TaskManager seed;
    private List<TaskManager> peerList = new ArrayList<>();

    @BeforeEach
    void setup() {

    }

    @AfterEach
    void cleanup() {
        if (seed != null) seed.shutdown();
        for (TaskManager peer : peerList) {

            peer.shutdown();
        }
        // 可选：删除临时目录

    }

    @Test
    void testMultiPeerDownloadsFromOneUtpSeedsReliably() throws InterruptedException {
        // === 启动两个 Seed (uTP 模式) ===
        int port1 = 30000;
        int peerAmount = 5;
        CountDownLatch handshakeLatch = new CountDownLatch(peerAmount); // 期望连上两个 seed
        AtomicInteger connectedPeers = new AtomicInteger(0);


        seed = new TaskManager(port1, TaskManagerConfig.defaultConfig().setEnableDht(false));
        configure(seed);
        seed.download(new File(TORRENT_PATH), new File(DOWNLOAD_DIR_BASE, "seed"));
        seed.addListener(event -> {
            if (event instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("Connected to peer: {}", peerHandshakeSuccessEvent.getPeer().getIpPort());
                connectedPeers.incrementAndGet();
                handshakeLatch.countDown();
            }
        });


        for (int i = 0; i < peerAmount; i++) {
            TaskManager peer = new TaskManager(33333 + i, TaskManagerConfig.defaultConfig().setEnableDht(false));
            configure(peer);
            peerList.add(peer);


            int ii = i;
            peer.addListener(event -> {
                if (event instanceof TorrentCompletedEvent completedEvent) {
                    List<PeerInfo> peers = completedEvent.getPeers();
                    for (PeerInfo peerInfo : peers) {
                        log.info("Completed download from peer: {},download:{},upload:{}", peerInfo.getIpPort(), peerInfo.getDownload(), peerInfo.getUpload());
                    }
                } else if (event instanceof TorrentDownloadSpeedEvent speedEvent) {
                    if (speedEvent.getSpeed() > 0 && speedEvent.getDownloadPercent() > 0) {
                        log.info("peer{} Download progress: {}%, speed: {} KB/s", ii,
                                speedEvent.getDownloadPercent(), speedEvent.getSpeed() / 1024.0);
//                    progressLatch.countDown();
                    }
                }
            });

            TorrentHandle peerTorrent = peer.download(new File(TORRENT_PATH), new File(DOWNLOAD_DIR_BASE, "peer_download" + i));
            peerTorrent.addAndConnectPeer("127.0.0.1", port1);
        }


        // 等待握手完成（最多 10 秒）
        boolean handshakesDone = handshakeLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(handshakesDone, "Peer should connect to both seeds within timeout");
        assertEquals(peerAmount, connectedPeers.get(), "Should have exactly 2 successful handshakes");


        Thread.sleep(50000000000L);


    }

    private void configure(TaskManager taskManager) {
        taskManager.setConnectionMode(ConnectionMode.UTP);
//        taskManager.uploadRateLimit(500 * 1024);
        taskManager.getTaskManagerConfig().setEnableUtPex(false);
        taskManager.getTaskManagerConfig().setEnableLsd(false);
    }
}
