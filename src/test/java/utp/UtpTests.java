package utp;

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
public class UtpTests {


    @Test
    public void startWithMagnet() throws InterruptedException {
        TaskManager taskManager = new TaskManager(33333);
        TorrentHandle torrentHandle = taskManager.download("magnet:?xt=urn:btih:e2467cbf021192c241367b892230dc1e05c0580e&dn=ubuntu-19.10-desktop-amd64.iso&tr=https%3A%2F%2Ftorrent.ubuntu.com%2Fannounce&tr=https%3A%2F%2Fipv6.torrent.ubuntu.com%2Fannounce", new File("D://torrent4j"));
//        TorrentHandle torrentHandle = taskManager.addMagnetUrl("magnet:?xt=urn:btih:359C5CB706CBB9D7FD40E9268597DBDBE994D3E0", new File("D://torrent4j"));
        taskManager.addListener(torrentEventData -> {
            if (torrentEventData instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("peer:{} connected", peerHandshakeSuccessEvent.getPeer().getIp());
            } else if (torrentEventData instanceof TorrentDownloadSpeedEvent downloadSpeedEvent) {
                log.info("当前下载速度：{}KB/s,当前进度：{}%", downloadSpeedEvent.getSpeed() / 1024, downloadSpeedEvent.getDownloadPercent());
            } else if (torrentEventData instanceof TorrentUploadSpeedEvent uploadSpeedEvent) {
                log.info("当前上传速度：{}KB/s", uploadSpeedEvent.getSpeed() / 1024);
            }
        });

        Thread.sleep(50000000);
    }


    @Test
    public void startWithTorrent() throws InterruptedException {
        TaskManager taskManager = new TaskManager(33333, TaskManagerConfig.defaultConfig().setEnableDht(false));
        taskManager.uploadRateLimit(1024 * 1024);
        TorrentHandle torrentHandle = taskManager.download(new File("D://111.torrent"), new File("D://torrent4j"));
        taskManager.addListener(torrentEventData -> {
            if (torrentEventData instanceof PeerHandshakeSuccessEvent peerHandshakeSuccessEvent) {
                log.info("peer:{} connected", peerHandshakeSuccessEvent.getPeer().getIp());
            } else if (torrentEventData instanceof TorrentDownloadSpeedEvent downloadSpeedEvent) {
                log.info("当前下载速度：{}KB/s,当前进度：{}%", downloadSpeedEvent.getSpeed() / 1024, downloadSpeedEvent.getDownloadPercent());
            } else if (torrentEventData instanceof TorrentUploadSpeedEvent uploadSpeedEvent) {
                log.info("当前上传速度：{}KB/s", uploadSpeedEvent.getSpeed() / 1024);
            }
        });

        Thread.sleep(50000000);
    }
}
