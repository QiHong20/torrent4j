import com.torrent4j.dht.DHTManager;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

@Slf4j
public class DhtTests {


    @Test
    public void testFindNode() throws InterruptedException {
        DHTManager dhtManager = new DHTManager(5001, null);
        dhtManager.start();
        Thread.sleep(500000);
    }


}
