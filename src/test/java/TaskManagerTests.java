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
public class TaskManagerTests {


    @Test
    public void startWithMagnet() throws InterruptedException {
        TaskManager taskManager = new TaskManager(33337);
        taskManager.downloadRateLimit(1024 * 1024);
        //设置下载协议
        taskManager.setConnectionMode(ConnectionMode.UTP);
        TorrentHandle torrentHandle = taskManager.download("magnet:?xt=urn:btih:e2467cbf021192c241367b892230dc1e05c0580e&dn=ubuntu-19.10-desktop-amd64.iso&tr=https%3A%2F%2Ftorrent.ubuntu.com%2Fannounce&tr=https%3A%2F%2Fipv6.torrent.ubuntu.com%2Fannounce", new File("D://torrent4j"));
        torrentHandle.addListener(torrentEventData -> {
            if (torrentEventData instanceof PeerHandshakeSuccessEvent peerConnectedEvent) {
                log.info("peer:{} connected", peerConnectedEvent.getPeer().getIp());
            } else if (torrentEventData instanceof TorrentDownloadSpeedEvent downloadSpeedEvent) {
                log.info("当前下载速度：{}KB/s,当前进度：{}%", downloadSpeedEvent.getSpeed() / 1024, torrentEventData.getTask().getDownloadRate());
            } else if (torrentEventData instanceof TorrentUploadSpeedEvent uploadSpeedEvent) {
                log.info("当前上传速度：{}KB/s", uploadSpeedEvent.getSpeed() / 1024);
            }
        });

        Thread.sleep(50000000);
    }


    @Test
    public void startWithTorrent() throws InterruptedException {
        TaskManager taskManager = new TaskManager(33333);
        taskManager.downloadRateLimit(1024 * 1024);
        //设置下载协议
//        taskManager.setConnectionMode(2);
        TorrentHandle torrentHandle = taskManager.download(new File("D://111.torrent"), new File("D://torrent4j"));
        torrentHandle.addListener(torrentEventData -> {
            if (torrentEventData instanceof PeerHandshakeSuccessEvent peerConnectedEvent) {
                log.info("peer:{} connected", peerConnectedEvent.getPeer().getIp());
            } else if (torrentEventData instanceof TorrentDownloadSpeedEvent downloadSpeedEvent) {
                log.info("当前下载速度：{}KB/s,当前进度：{}%", downloadSpeedEvent.getSpeed() / 1024, torrentEventData.getTask().getDownloadRate());
                log.info("当前上传限速实时速度：{}KB/s", downloadSpeedEvent.getTask()
                        .getTaskManager()
                        .getGlobalTrafficShapingHandler()
                        .trafficCounter().lastWrittenBytes() / 1024);
            } else if (torrentEventData instanceof TorrentUploadSpeedEvent uploadSpeedEvent) {
                log.info("当前上传速度：{}KB/s", uploadSpeedEvent.getSpeed() / 1024);
                log.info("当前上传限速实时速度：{}KB/s", uploadSpeedEvent.getTask()
                        .getTaskManager()
                        .getGlobalTrafficShapingHandler()
                        .trafficCounter().lastWrittenBytes() / 1024);

            }
        });

        Thread.sleep(50000000);
    }
}
