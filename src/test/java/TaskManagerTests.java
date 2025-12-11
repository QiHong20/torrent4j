import com.torrent4j.manager.TaskManager;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;

@Slf4j
public class TaskManagerTests {


    @Test
    public void start() throws InterruptedException {
        TaskManager taskManager = new TaskManager(5000);
        taskManager.addMagnetUrl("magnet:?xt=urn:btih:e2467cbf021192c241367b892230dc1e05c0580e&dn=ubuntu-19.10-desktop-amd64.iso&tr=https%3A%2F%2Ftorrent.ubuntu.com%2Fannounce&tr=https%3A%2F%2Fipv6.torrent.ubuntu.com%2Fannounce", new File("D://torrent4j"));
        Thread.sleep(50000000);
    }
}
