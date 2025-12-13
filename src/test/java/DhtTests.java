import com.torrent4j.dht.DHTManager;
import com.torrent4j.manager.TaskManager;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

@Slf4j
public class DhtTests {


    @Test
    public void testFindNode() throws InterruptedException {
        TaskManager taskManager = new TaskManager(33333);
        DHTManager dhtManager = new DHTManager( taskManager);
        dhtManager.start();
        Thread.sleep(500000);
    }


}
