package dht;

import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.TaskManagerConfig;
import io.netty.util.ResourceLeakDetector;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

@Slf4j
public class DhtTests {


    @Test
    public void testFindNode() throws InterruptedException {
        ResourceLeakDetector.setLevel(ResourceLeakDetector.Level.ADVANCED);
        TaskManager taskManager = new TaskManager(33333, TaskManagerConfig.defaultConfig().setEnableDht(false));
        taskManager.startDhtNetwork();
        Thread.sleep(5000000);
    }


}
