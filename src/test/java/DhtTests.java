import com.torrent4j.dht.DHT;
import com.torrent4j.dht.utils.DhtMessage;
import com.torrent4j.utils.Bencoding;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Slf4j
public class DhtTests {


    @Test
    public void testBencode() {
//        get_peers Query = {"t":"aa", "y":"q", "q":"get_peers", "a": {"id":"abcdefghij0123456789", "info_hash":"mnopqrstuvwxyz123456"}}
//bencoded = d1:ad2:id20:abcdefghij01234567899:info_hash20:mnopqrstuvwxyz123456e1:q9:get_peers1:t2:aa1:y1:qe
        Map<String, Object> getPeersQueryData = DhtMessage.getGetPeersQueryData("aa", "abcdefghij0123456789", "mnopqrstuvwxyz123456");
        byte[] encode = Bencoding.encode(getPeersQueryData);
        log.info(new String(encode, StandardCharsets.UTF_8));
    }

    @Test
    public void testFindNode() throws InterruptedException {
        DHT dht = new DHT(5001);
        dht.start();
        Thread.sleep(500000);
    }

    @Test
    public void testGetPeers() throws InterruptedException {
        DHT dht = new DHT(5001);
        dht.start();

        dht.queryPeers("e2467cbf021192c241367b892230dc1e05c0580e");

        Thread.sleep(500000);
    }
}
