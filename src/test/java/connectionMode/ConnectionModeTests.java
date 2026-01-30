package connectionMode;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.event.PeerHandshakeSuccessEvent;
import com.torrent4j.manager.event.TorrentDownloadSpeedEvent;
import com.torrent4j.manager.event.TorrentUploadSpeedEvent;
import com.torrent4j.model.TaskManagerConfig;
import com.torrent4j.model.TorrentHandle;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;

@Slf4j
public class ConnectionModeTests {

    private int port = 5001;




    /**
     * 从一个peer,通过torrentFile下载全部（metadataInfo 、file piece
     */
    @Test
    public void utpDownload() throws InterruptedException {
        TaskManager taskManager = new TaskManager(port - 1, TaskManagerConfig.defaultConfig().setEnableDht(false));
//        taskManager.setReadLimit(100 * 1024);
        taskManager.setConnectionMode(ConnectionMode.TCP);
        TorrentHandle torrentHandle = taskManager.download(new File("D://111.torrent"), new File("D://testDownloadself121901"));
        taskManager.addListener(torrentEventData -> {
            if (torrentEventData instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("peer:{} connected", peerHandshakeSuccessEvent.getPeer().getIp());
            } else if (torrentEventData instanceof TorrentDownloadSpeedEvent downloadSpeedEvent) {
                log.info("当前下载速度：{}KB/s,当前进度：{}%", downloadSpeedEvent.getSpeed() / 1024, downloadSpeedEvent.getDownloadPercent());
            } else if (torrentEventData instanceof TorrentUploadSpeedEvent uploadSpeedEvent) {
                log.info("当前上传速度：{}KB/s", uploadSpeedEvent.getSpeed() / 1024);
            }
        });
        torrentHandle.addAndConnectPeer("127.0.0.1", port + 2);
//        torrentHandle.addAndConnectPeer("192.168.2.62", 12560);
//        torrentHandle.addAndConnectPeer("36.225.141.217", 21141);
//        torrentHandle.addAndConnectPeer("2409:8a28:27cb:67b0:9209:d0ff:fe40:562f", 24676);
        Thread.sleep(5000000);
    }


    /**
     * 从一个peer,通过torrentFile下载全部（metadataInfo 、file piece
     */
    @Test
    public void seed() throws InterruptedException {
        TaskManager taskManager = new TaskManager(port + 2, TaskManagerConfig.defaultConfig().setEnableDht(false));
        taskManager.setConnectionMode(ConnectionMode.UTP);
        taskManager.uploadRateLimit(100 * 1024);
        TorrentHandle torrentHandle = taskManager.download(new File("D://111.torrent"), new File("D://testDownload"));
        Thread.sleep(500000);
    }


    /**
     * 从一个peer,通过torrentFile下载全部（metadataInfo 、file piece
     */
    @Test
    public void seedTcp() throws InterruptedException {
        TaskManager taskManager = new TaskManager(port + 2, TaskManagerConfig.defaultConfig().setEnableDht(false));
        taskManager.setConnectionMode(ConnectionMode.TCP);
        taskManager.uploadRateLimit(100 * 1024);
        TorrentHandle torrentHandle = taskManager.download(new File("D://111.torrent"), new File("D://testDownload"));
        Thread.sleep(50000000);
    }


    /**
     * 从一个peer,通过torrentFile下载全部（metadataInfo 、file piece
     */
    @Test
    public void utpTcpDownload() throws InterruptedException {
        TaskManager taskManager = new TaskManager(port - 1, TaskManagerConfig.defaultConfig().setEnableDht(false));
//        taskManager.setReadLimit(100 * 1024);
        taskManager.setConnectionMode(ConnectionMode.UTP_TCP);
        TorrentHandle torrentHandle = taskManager.download(new File("D://111.torrent"), new File("D://testDownloadself121901"));
        taskManager.addListener(torrentEventData -> {
            if (torrentEventData instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("peer:{} connected", peerHandshakeSuccessEvent.getPeer().getIp());
            } else if (torrentEventData instanceof TorrentDownloadSpeedEvent downloadSpeedEvent) {
                log.info("当前下载速度：{}KB/s,当前进度：{}%", downloadSpeedEvent.getSpeed() / 1024, downloadSpeedEvent.getDownloadPercent());
            } else if (torrentEventData instanceof TorrentUploadSpeedEvent uploadSpeedEvent) {
                log.info("当前上传速度：{}KB/s", uploadSpeedEvent.getSpeed() / 1024);
            }
        });
        torrentHandle.addAndConnectPeer("127.0.0.1", port + 2);
//        torrentHandle.addAndConnectPeer("192.168.2.62", 12560);
//        torrentHandle.addAndConnectPeer("36.225.141.217", 21141);
//        torrentHandle.addAndConnectPeer("2409:8a28:27cb:67b0:9209:d0ff:fe40:562f", 24676);
        Thread.sleep(5000000);
    }

}
