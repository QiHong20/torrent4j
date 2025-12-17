import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.event.PeerHandshakeSuccessEvent;
import com.torrent4j.manager.event.TorrentDownloadSpeedEvent;
import com.torrent4j.manager.event.TorrentUploadSpeedEvent;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.TorrentHandle;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;

@Slf4j
public class FetchMagnetTests {
    @Test
    public void startWithMagnet() throws InterruptedException {
        TaskManager taskManager = new TaskManager(33331);
//        taskManager.setWriteLimit(1024 * 1024);
        //设置下载协议
//        taskManager.setConnectionMode(2);
        MetadataInfo metadataInfo = taskManager.fetchMagnet("magnet:?xt=urn:btih:e2467cbf021192c241367b892230dc1e05c0580e&dn=ubuntu-19.10-desktop-amd64.iso&tr=https%3A%2F%2Ftorrent.ubuntu.com%2Fannounce&tr=https%3A%2F%2Fipv6.torrent.ubuntu.com%2Fannounce", 60);
        log.info("{}", metadataInfo);
        Thread.sleep(50000000);
    }
}
