package utp;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.taskevent.PeerHandshakeSuccessEvent;
import com.torrent4j.manager.taskevent.TorrentDownloadSpeedEvent;
import com.torrent4j.manager.taskevent.TorrentUploadSpeedEvent;
import com.torrent4j.model.TorrentHandle;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;

@Slf4j
public class UtpPeerConnectionManagerTests {

    private int port = 5001;


    /**
     * 从一个peer,通过magnet下载全部（metadataInfo 、file piece
     * TODO metadata 从高版本transmission 和qbittorrent中获取有问题，先测试torrent文件
     */
    @Test
    public void downloadAllFromOnePeerAndMagnetLink() throws InterruptedException {
        TaskManager taskManager = new TaskManager(port, false);
        taskManager.uploadRateLimit(1024 * 1024);
        taskManager.setConnectionMode(ConnectionMode.UTP);

        TorrentHandle torrentHandle = taskManager.download("magnet:?xt=urn:btih:e2467cbf021192c241367b892230dc1e05c0580e", new File("D://testDownload"));
        torrentHandle.addAndConnectPeer("192.168.3.32", 12560);
        Thread.sleep(500000);
    }


    /**
     * 从一个peer,通过torrentFile下载全部（metadataInfo 、file piece
     */
    @Test
    public void downloadAllFromOnePeerAndTorrentFile() throws InterruptedException {
        TaskManager taskManager = new TaskManager(port - 1, false);
//        taskManager.setReadLimit(100 * 1024);
        taskManager.setConnectionMode(ConnectionMode.UTP);
        TorrentHandle torrentHandle = taskManager.download(new File("D://111.torrent"), new File("D://testDownloadself121901"));
        torrentHandle.addListener(torrentEventData -> {
            if (torrentEventData instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("peer:{} connected", peerHandshakeSuccessEvent.getPeer().getIp());
            } else if (torrentEventData instanceof TorrentDownloadSpeedEvent downloadSpeedEvent) {
                log.info("当前下载速度：{}KB/s,当前进度：{}%", downloadSpeedEvent.getSpeed() / 1024, torrentEventData.getTask().getDownloadRate());
            } else if (torrentEventData instanceof TorrentUploadSpeedEvent uploadSpeedEvent) {
                log.info("当前上传速度：{}KB/s", uploadSpeedEvent.getSpeed() / 1024);
            }
        });
        torrentHandle.addAndConnectPeer("127.0.0.1", port + 1);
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
        TaskManager taskManager = new TaskManager(port + 1, false);
        taskManager.uploadRateLimit(100 * 1024);
        TorrentHandle torrentHandle = taskManager.download(new File("D://111.torrent"), new File("D://testDownload"));
        Thread.sleep(500000);
    }


}
