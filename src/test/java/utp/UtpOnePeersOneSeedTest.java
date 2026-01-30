package utp;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.ServerEncryptionMode;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.event.*;
import com.torrent4j.model.PeerInfo;
import com.torrent4j.model.TaskManagerConfig;
import com.torrent4j.model.TorrentHandle;
import com.torrent4j.utp.model.UtpConnection;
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
public class UtpOnePeersOneSeedTest {
    private static final int TEST_TIMEOUT_SECONDS = 15;
    private static final String TORRENT_PATH = "D://testTorrent.torrent"; // 建议放测试资源目录
    private static final File DOWNLOAD_DIR_BASE = new File("D://torrent4j");

    private TaskManager seed;
    private TaskManager peer;
    private File downloadDir;
    // === 启动两个 Seed (uTP 模式) ===
    private static final int port1 = 30005;

    private static final int peerPort = 40002;

    @BeforeEach
    void setup() {
        downloadDir = new File(DOWNLOAD_DIR_BASE, "peer_download1");
        downloadDir.mkdirs();
    }

    @AfterEach
    void cleanup() {
        if (seed != null) seed.shutdown();
        if (peer != null) peer.shutdown();
        // 可选：删除临时目录

    }

    @Test
    public void seed() throws InterruptedException {
        _seed();
        Thread.sleep(500000000L);
    }

    public void _seed() throws InterruptedException {

        seed = new TaskManager(port1, TaskManagerConfig.defaultConfig().setEnableDht(false));
        configure(seed);
        seed.addListener(event -> {
            if (event instanceof TorrentCheckedEvent checkedEvent) {
                log.info("seed 种子检查完成:{}", checkedEvent.finishedFiles());
            } else if (event instanceof TorrentCheckingEvent checkingEvent) {
                log.info("seed 种子校验进度:{}", checkingEvent.getProgress());
            } /*else if (event instanceof TorrentUploadSpeedEvent speedEvent) {
                log.info("seed upload speed: {} KB/s", speedEvent.getSpeed() / 1024.0);
            }*/
        });
        seed.download(new File(TORRENT_PATH), new File(DOWNLOAD_DIR_BASE, "seed"));


        new Thread(() -> {
            //定时打印utpConnection发送数据的积压情况
            while (true) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                UtpConnection utpConnection = seed.getUdpServer().getUtpConnectionManager().getUtpConnection("127.0.0.1", peerPort);
                if (utpConnection != null) {
//                    log.info("utpConnection发送数据的队列大小:{}", utpConnection.getCacheSendCount());
//                    log.info("utpConnection发送数据的积压情况:{}", utpConnection.getCacheSendUnSendCount());
//                    log.info("utpConnection接收数据的积压情况:{}", utpConnection.getCacheReceiveCount());
//                    log.info("utpConnection数据处理器的积压情况:{}", utpConnection.getDispatcherConditionBytes());
                }
            }
        }).start();

    }


    @Test
    void testOnePeerOneSeed() throws InterruptedException {
        _seed();
        // === 等待关键事件 ===
        CountDownLatch handshakeLatch = new CountDownLatch(1); // 期望连上两个 seed
        CountDownLatch download1Latch = new CountDownLatch(1);  // 期望有下载进度
        AtomicInteger connectedPeers = new AtomicInteger(0);
        // === 启动 两个Peer 并连接一个 Seed ===
        peer = new TaskManager(peerPort, TaskManagerConfig.defaultConfig().setEnableDht(false));
        configure(peer);
        peer.addListener(event -> {
            if (event instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("Connected to peer: {}", peerHandshakeSuccessEvent.getPeer().getIpPort());
                connectedPeers.incrementAndGet();
                handshakeLatch.countDown();
            } else if (event instanceof TorrentCompletedEvent completedEvent) {
                List<PeerInfo> peers = completedEvent.getPeers();
                for (PeerInfo peerInfo : peers) {
                    log.info("Completed download from peer: {},download:{},upload:{}", peerInfo.getIpPort(), peerInfo.getDownload(), peerInfo.getUpload());
                }
                download1Latch.countDown();
            } else if (event instanceof TorrentDownloadSpeedEvent speedEvent) {
                log.info("peer1 Download progress: {}%,speed  : {} KB/s", speedEvent.getDownloadPercent(), speedEvent.getSpeed() / 1024.0);
            }
        });
        TorrentHandle peerTorrent1 = peer.download(new File(TORRENT_PATH), downloadDir);
//        new Thread(() -> {
//            //定时打印utpConnection发送数据的积压情况
//            while (true) {
//                try {
//                    Thread.sleep(1000);
//                } catch (InterruptedException e) {
//                    throw new RuntimeException(e);
//                }
//                UtpConnection utpConnection = peer.getUdpServer().getUtpConnectionManager().getUtpConnection("127.0.0.1", port1);
//                if (utpConnection != null) {
//                    log.info("utpConnection发送数据的队列大小:{}", utpConnection.getCacheSendCount());
//                    log.info("utpConnection发送数据的积压情况:{}", utpConnection.getCacheSendUnSendCount());
//                    log.info("utpConnection接收数据的积压情况:{}", utpConnection.getCacheReceiveCount());
//                    log.info("utpConnection数据处理器的积压情况:{}", utpConnection.getDispatcherConditionBytes());
//                    log.info("当前内部block缓存：{}KB", peerTorrent1.getTask().getPieceManager().getMemoryBlockCacheBytes() / 1024);
//                    log.info("当前下载pieces {}:[{}]", peerTorrent1.getTask().getPieceManager().getDownloadingPieces().size(), peerTorrent1.getTask().getPieceManager().getDownloadingPieces().stream().map(v -> String.format("%d:%.2f%%", v, peerTorrent1.getTask().getPieceManager().getDownloadingPercent(v) * 100)).collect(Collectors.joining(",")));
//                    log.info("当前下载完成的pieces {}:[{}]", peerTorrent1.getTask().getPieceManager().getDownloadDonePieces().size(), peerTorrent1.getTask().getPieceManager().getDownloadDonePieces());
//
//                }
//            }
//        }).start();

        peerTorrent1.addAndConnectPeer("127.0.0.1", port1);


        // 等待握手完成（最多 10 秒）
        boolean handshakesDone = handshakeLatch.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertTrue(handshakesDone, "Peer should connect to both seeds within timeout");
        assertEquals(1, connectedPeers.get(), "Should have exactly 2 successful handshakes");


        // 等待下载完成（最多 15 秒）
        boolean download1Complete = download1Latch.await(120, TimeUnit.SECONDS);
        assertTrue(download1Complete, "Peer1 should complete download within timeout");


    }


    @Test
    void onlyPeer() throws InterruptedException {
        // === 等待关键事件 ===
        CountDownLatch handshakeLatch = new CountDownLatch(1); // 期望连上两个 seed
        CountDownLatch download1Latch = new CountDownLatch(1);  // 期望有下载进度
        AtomicInteger connectedPeers = new AtomicInteger(0);
        // === 启动 两个Peer 并连接一个 Seed ===
        peer = new TaskManager(peerPort, TaskManagerConfig.defaultConfig().setEnableDht(false));
        configure(peer);
        peer.addListener(event -> {
            if (event instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("Connected to peer: {}", peerHandshakeSuccessEvent.getPeer().getIpPort());
                connectedPeers.incrementAndGet();
                handshakeLatch.countDown();
            } else if (event instanceof TorrentCompletedEvent completedEvent) {
                List<PeerInfo> peers = completedEvent.getPeers();
                for (PeerInfo peerInfo : peers) {
                    log.info("Completed download from peer: {},download:{},upload:{}", peerInfo.getIpPort(), peerInfo.getDownload(), peerInfo.getUpload());
                }
                download1Latch.countDown();
            } else if (event instanceof TorrentCheckedEvent checkedEvent) {
                log.info("TorrentCheckedEvent,{}:{}", checkedEvent.handle().progress(), checkedEvent.finishedFiles());
            }
        });
        TorrentHandle peerTorrent1 = peer.download(new File(TORRENT_PATH), downloadDir);

        peerTorrent1.addAndConnectPeer("127.0.0.1", port1);


        Thread.sleep(5000000L);
    }

    private void configure(TaskManager taskManager) {
        taskManager.setConnectionMode(ConnectionMode.UTP);
        taskManager.setServerEncryptionMode(ServerEncryptionMode.ENCRYPTION_ONLY);
//        taskManager.uploadRateLimit(200 * 1024);
        taskManager.getTaskManagerConfig().setEnableUtPex(false);
        taskManager.getTaskManagerConfig().setEnableLsd(false);
//        taskManager.getTaskManagerConfig().getLogConfig().setEnableUtp(true);
        taskManager.getTaskManagerConfig().getLogConfig().setEnableMse(true);
        taskManager.getTaskManagerConfig().getLogConfig().setEnablePeerMessage(true);

    }
}
