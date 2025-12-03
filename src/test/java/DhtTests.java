import com.torrent4j.dht.DHTManager;
import com.torrent4j.dht.utils.DhtMessage;
import com.torrent4j.utils.Bencoding;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Slf4j
public class DhtTests {



    @Test
    public void testFindNode() throws InterruptedException {
        DHTManager dhtManager = new DHTManager(5001);
        dhtManager.start();
        Thread.sleep(500000);
    }


}
