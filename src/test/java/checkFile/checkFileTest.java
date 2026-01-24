package checkFile;

import com.torrent4j.enums.FilePriority;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.event.*;
import com.torrent4j.model.PeerInfo;
import com.torrent4j.model.TaskConfig;
import com.torrent4j.model.TorrentHandle;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class checkFileTest {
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

        downloadDir.delete();
    }

    @Test
    void testIgnoreFile() throws InterruptedException {
        // === 启动两个 Seed (uTP 模式) ===
        int port1 = 30000;
        // === 等待关键事件 ===
        CountDownLatch handshakeLatch = new CountDownLatch(1); // 期望连上两个 seed
        CountDownLatch fileCompleteLatch = new CountDownLatch(5);  // 期望有下载进度
        AtomicInteger connectedPeers = new AtomicInteger(0);

        CountDownLatch torrentCompleteLatch = new CountDownLatch(1);

        seed = new TaskManager(port1, false);
        configure(seed);
        seed.addListener(event -> {
            if (event instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("Connected to peer: {}", peerHandshakeSuccessEvent.getPeer().getIpPort());
                connectedPeers.incrementAndGet();
                handshakeLatch.countDown();
            }
        });
        seed.download(new File(TORRENT_PATH), new File(DOWNLOAD_DIR_BASE, "seed"));


        // === 启动 两个Peer 并连接一个 Seed ===
        peer = new TaskManager(33333, false);
        configure(peer);
        TaskConfig taskConfig = new TaskConfig();
//        taskConfig.setFilePriority(0, FilePriority.FOUR);
//        taskConfig.setFilePriority(1, FilePriority.FOUR);
        taskConfig.setFilePriority(2, FilePriority.FOUR);
        taskConfig.setFilePriority(3, FilePriority.FOUR);
        taskConfig.setFilePriority(4, FilePriority.FOUR);
        taskConfig.setFilePriority(5, FilePriority.FOUR);
//        taskConfig.setFilePriority(6, FilePriority.FOUR);
//        taskConfig.setFilePriority(7, FilePriority.FOUR);
//        taskConfig.setFilePriority(8, FilePriority.FOUR);
//        taskConfig.setFilePriority(9, FilePriority.FOUR);
        taskConfig.setDefaultFilePriority(FilePriority.IGNORE);
        peer.addListener(event -> {
            if (event instanceof TorrentCompletedEvent completedEvent) {
                List<PeerInfo> peers = completedEvent.getPeers();
                for (PeerInfo peerInfo : peers) {
                    log.info("Completed download from peer: {},download:{},upload:{}", peerInfo.getIpPort(), peerInfo.getDownload(), peerInfo.getUpload());
                }
                torrentCompleteLatch.countDown();

            } else if (event instanceof TorrentDownloadSpeedEvent speedEvent) {
                if (speedEvent.getSpeed() > 0 && speedEvent.getDownloadPercent() > 0) {
                    log.info("peer1 Download progress: {}%, speed: {} KB/s",
                            speedEvent.getDownloadPercent(), speedEvent.getSpeed() / 1024.0);
//                    progressLatch.countDown();
                }
            } else if (event instanceof TorrentFileCompletedEvent fileCompletedEvent) {
                log.info("File completed: {}", fileCompletedEvent.getFileName());
                log.info("task status :{}%", fileCompletedEvent.handle().progress() * 100);
                fileCompleteLatch.countDown();

            } else if (event instanceof TorrentCheckingEvent torrentCheckingEvent) {
                log.info("torrent checking,progress:{}", torrentCheckingEvent.getProgress());

            } else if (event instanceof TorrentCheckedEvent torrentCheckedEvent) {
                log.info("torrent checked,progress:{},finishedFiles:{}", torrentCheckedEvent.handle().progress(), torrentCheckedEvent.finishedFiles());
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                torrentCheckedEvent.handle().checkFile();
            }
        });
        TorrentHandle peerTorrent = peer.download(new File(TORRENT_PATH), downloadDir, taskConfig);

        peerTorrent.addAndConnectPeer("127.0.0.1", port1);


        Thread.sleep(5000000000L);


    }

    private void configure(TaskManager taskManager) {
//        taskManager.setConnectionMode(ConnectionMode.UTP);
//        taskManager.uploadRateLimit(1024 * 1024);
        taskManager.getTaskManagerConfig().setEnableUtPex(false);
        taskManager.getTaskManagerConfig().setEnableLsd(false);
    }
}
