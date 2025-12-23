package dht;

import com.torrent4j.manager.TaskManager;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

@Slf4j
public class DhtTests {


    @Test
    public void testFindNode() throws InterruptedException {
        TaskManager taskManager = new TaskManager(33333,false);
        taskManager.startDhtNetwork();
        Thread.sleep(5000000);
    }


}
