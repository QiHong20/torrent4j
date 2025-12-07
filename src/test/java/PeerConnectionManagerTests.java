import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.MetadataPieceManager;
import com.torrent4j.manager.PeersConnectionManager;
import com.torrent4j.utils.ByteUtils;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.util.Random;

@Slf4j
public class PeerConnectionManagerTests {


    @Test
    public void downloadOnePeerMetadata() throws InterruptedException {

        byte[] peerId = new byte[20];
        Random random = new Random();
        random.nextBytes(peerId);
        PeersConnectionManager peersConnectionManager = new PeersConnectionManager(peerId, 5000);
        peersConnectionManager.start();

        String fileInfoHash = "e2467cbf021192c241367b892230dc1e05c0580e";
//        Peer peer = new Peer(ByteUtils.hex2Bytes(fileInfoHash), "192.168.3.32", 51413, "IPv4");
        Peer peer = new Peer(ByteUtils.hex2Bytes(fileInfoHash), "192.168.3.53", 52045, "IPv4");
        peer.setMetadataPieceManager(new MetadataPieceManager(fileInfoHash,"D://testDownload.torrent"));
        peersConnectionManager.connectToPeer(peer);
        Thread.sleep(500000);
    }
}
