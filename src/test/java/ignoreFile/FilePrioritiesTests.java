package ignoreFile;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.EncryptionMode;
import com.torrent4j.enums.FilePriority;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.TaskConfig;
import com.torrent4j.model.TorrentHandle;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;

@Slf4j
public class FilePrioritiesTests {

    private int port = 5001;

    /**
     * 从一个peer,通过torrentFile下载全部（metadataInfo 、file piece
     */
    @Test
    public void downloadPriority() throws InterruptedException {
        TaskManager taskManager = new TaskManager(port, false);
//        taskManager.setWriteLimit(1024 * 1024);
        taskManager.setConnectionMode(ConnectionMode.UTP);
//        taskManager.setConnectionMode(ConnectionMode.TCP);
//        taskManager.setConnectionMode(ConnectionMode.TCP);
        taskManager.setEncryptionMode(EncryptionMode.PLAINTEXT);
//        taskManager.setEncryptionMode(EncryptionMode.NOT_ENCRYPTION);
        MetadataInfo metadataInfo = taskManager.getMetadataInfo(new File("D://testIgnore.torrent"));

        TaskConfig taskConfig = new TaskConfig();
        taskConfig.setFilePriority(1, FilePriority.FOUR);
//        taskConfig.setFilePriority(2, FilePriority.FOUR);
//        taskConfig.setFilePriority(3, FilePriority.FOUR);

        taskConfig.setDefaultFilePriority( FilePriority.IGNORE);

        TorrentHandle torrentHandle = taskManager.download(
                metadataInfo,
                new File("D://testDownloadtestIgnore"),
                taskConfig
        );
//        torrentHandle.addAndConnectPeer("127.0.0.1", 33333);
//        torrentHandle.addAndConnectPeer("127.0.0.1", port + 1);
        torrentHandle.addAndConnectPeer("192.168.2.71", 12560);

        Thread.sleep(500000);
    }




}
