package lsd;

import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.TaskManagerConfig;
import org.junit.jupiter.api.Test;

import java.io.File;

public class LSDTests {
    @Test
    public void download() throws InterruptedException {
        TaskManager taskManager = new TaskManager(33333, TaskManagerConfig.defaultConfig().setEnableDht(false));
        taskManager.getTaskManagerConfig().getLogConfig().setEnableLsd(true);
//        taskManager.getTaskManagerConfig().getLogConfig().setEnableUtp(true);

        taskManager.download("magnet:?xt=urn:btih:0ed84aa0b49c6c40f04df762bc19a0b3d536805a&dn=testTorrent&xl=47072172", new File("D://testDownload0106"));
        Thread.sleep(5000000000L);
    }
}
