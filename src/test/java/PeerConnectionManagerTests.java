import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.MetadataPieceManager;
import com.torrent4j.manager.PeersConnectionManager;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.manager.TcpConnectionManager;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.utils.ByteUtils;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.util.Random;

@Slf4j
public class PeerConnectionManagerTests {

    private int port = 5000;

    /**
     * 从一个peer下载metainfo
     */
    @Test
    public void downloadMetadataFromOnePeer() throws InterruptedException {

        byte[] peerId = new byte[20];
        Random random = new Random();
        random.nextBytes(peerId);
//        TaskManager taskManager = new TaskManager(5000);
        TcpConnectionManager tcpConnectionManager = new TcpConnectionManager(peerId, port);
        tcpConnectionManager.start();
        PeersConnectionManager peersConnectionManager = new PeersConnectionManager(peerId, 5000, tcpConnectionManager);
//        peersConnectionManager.start();
        String fileInfoHash = "e2467cbf021192c241367b892230dc1e05c0580e";
        Peer peer = new Peer(ByteUtils.hex2Bytes(fileInfoHash), "192.168.2.39", 14194, "IPv4");
//        Peer peer = new Peer(ByteUtils.hex2Bytes(fileInfoHash), "192.168.3.53", 52045, "IPv4");
        MetadataPieceManager metadataPieceManager = new MetadataPieceManager(fileInfoHash, "D://testDownload.torrent");
        peer.setMetadataPieceManager(metadataPieceManager);
        peersConnectionManager.connectToPeer(peer);
        Thread.sleep(500000);
    }


    /**
     * 从一个peer,通过magnet下载全部（metadataInfo 、file piece
     * TODO metadata 从高版本transmission 和qbittorrent中获取有问题，先测试torrent文件
     */
    @Test
    public void downloadAllFromOnePeerAndMagnetLink() throws InterruptedException {

        byte[] peerId = new byte[20];
        Random random = new Random();
        random.nextBytes(peerId);
//        TaskManager taskManager = new TaskManager(5000);
        TcpConnectionManager tcpConnectionManager = new TcpConnectionManager(peerId, port);
        tcpConnectionManager.start();
        PeersConnectionManager peersConnectionManager = new PeersConnectionManager(peerId, port, tcpConnectionManager);


//        peersConnectionManager.start();
        String fileInfoHash = "e2467cbf021192c241367b892230dc1e05c0580e";
//        Peer peer = new Peer(ByteUtils.hex2Bytes(fileInfoHash), "192.168.2.39", 51413, "IPv4");
        Peer peer = new Peer(ByteUtils.hex2Bytes(fileInfoHash), "192.168.3.32", 12560, "IPv4");
//        Peer peer = new Peer(ByteUtils.hex2Bytes(fileInfoHash), "192.168.3.53", 52045, "IPv4");
        MetadataPieceManager metadataPieceManager = new MetadataPieceManager(fileInfoHash, "D://testDownload.torrent");
        PieceManager pieceManager = new PieceManager(fileInfoHash, "D://testDownload");
        peer.setMetadataPieceManager(metadataPieceManager);
        peer.setPieceManager(pieceManager);
        peersConnectionManager.connectToPeer(peer);
        Thread.sleep(500000);
    }


    /**
     * 从一个peer,通过torrentFile下载全部（metadataInfo 、file piece
     */
    @Test
    public void downloadAllFromOnePeerAndTorrentFile() throws InterruptedException {
//        MetadataInfo metadataInfo = new MetadataInfo("D://testDownload.torrent");
        MetadataInfo metadataInfo = new MetadataInfo("D://111.torrent");
//        MetadataInfo metadataInfo = new MetadataInfo("D://testMulti.torrent");

        byte[] peerId = new byte[20];
        Random random = new Random();
        random.nextBytes(peerId);
//        TaskManager taskManager = new TaskManager(5000);
        TcpConnectionManager tcpConnectionManager = new TcpConnectionManager(peerId, port);
        tcpConnectionManager.start();
        PeersConnectionManager peersConnectionManager = new PeersConnectionManager(peerId, port, tcpConnectionManager);

//        peersConnectionManager.start();
        String fileInfoHash = metadataInfo.getInfoHashHex();
//        Peer peer = new Peer(ByteUtils.hex2Bytes(fileInfoHash), "192.168.2.39", 51413, "IPv4");
        Peer peer = new Peer(ByteUtils.hex2Bytes(fileInfoHash), "192.168.2.45", 14194, "IPv4");
//        Peer peer = new Peer(ByteUtils.hex2Bytes(fileInfoHash), "192.168.3.53", 52045, "IPv4");
        MetadataPieceManager metadataPieceManager = new MetadataPieceManager(fileInfoHash, "D://222.torrent");
        PieceManager pieceManager = new PieceManager(fileInfoHash, "D://testDownload");
        pieceManager.init(metadataInfo);
        peer.setMetadataPieceManager(metadataPieceManager);
        peer.setPieceManager(pieceManager);
        peersConnectionManager.connectToPeer(peer);
        Thread.sleep(500000);
    }
}
