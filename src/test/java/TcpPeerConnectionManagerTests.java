import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.TorrentHandle;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;

@Slf4j
public class TcpPeerConnectionManagerTests {

    private int port = 5001;


    /**
     * 从一个peer,通过magnet下载全部（metadataInfo 、file piece
     * TODO metadata 从高版本transmission 和qbittorrent中获取有问题，先测试torrent文件
     */
    @Test
    public void downloadAllFromOnePeerAndMagnetLink() throws InterruptedException {
        TaskManager taskManager = new TaskManager(port, false);
        taskManager.setWriteLimit(1024 * 1024);
        TorrentHandle torrentHandle = taskManager.addMagnetUrl("magnet:?xt=urn:btih:e2467cbf021192c241367b892230dc1e05c0580e", new File("D://testDownload"));
        torrentHandle.addAndConnectPeer("192.168.2.54", 12560);
        Thread.sleep(500000);


    }


    /**
     * 从一个peer,通过torrentFile下载全部（metadataInfo 、file piece
     */
    @Test
    public void downloadAllFromOnePeerAndTorrentFile() throws InterruptedException {
        TaskManager taskManager = new TaskManager(port, false);
//        taskManager.setWriteLimit(1024 * 1024);
        TorrentHandle torrentHandle = taskManager.addTorrentFile(new File("D://111.torrent"), new File("D://testDownloadSelf"));
//        torrentHandle.addAndConnectPeer("127.0.0.1", 33333);
//        torrentHandle.addAndConnectPeer("127.0.0.1", port + 1);
        torrentHandle.addAndConnectPeer("192.168.2.54", 12560);

        Thread.sleep(500000);
    }


    /**
     * 从一个peer,通过torrentFile下载全部（metadataInfo 、file piece
     */
    @Test
    public void seed() throws InterruptedException {
        TaskManager taskManager = new TaskManager(port + 1, false);
        taskManager.setWriteLimit(1024 * 1024);
        TorrentHandle torrentHandle = taskManager.addTorrentFile(new File("D://111.torrent"), new File("D://testDownload"));

        Thread.sleep(500000);

    }


}
