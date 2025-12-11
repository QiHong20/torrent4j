package com.torrent4j.manager;

import com.torrent4j.dht.DHTManager;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.model.MetadataInfo;
import lombok.Getter;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 任务实体
 */
public class Task {

    @Getter
    private final String infoHash;
    /**
     * 元数据
     */
    private MetadataInfo metadataInfo;
    /**
     * piece 管理器
     */
    @Getter
    private final PieceManager pieceManager;

    /**
     * 元数据管理器
     */
    @Getter
    private final MetadataPieceManager metadataPieceManager;

    @Getter
    private PeersConnectionManager peersConnectionManager;

    /**
     * 单线程池 用于查找peer
     */
    private final ExecutorService queryPeerExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService foundPeerExecutor = Executors.newSingleThreadExecutor();

//    public Task(String infoHash, PieceManager pieceManager, MetadataPieceManager metadataPieceManager, PeersConnectionManager peersConnectionManager) {
//        this.infoHash = infoHash;
//        this.pieceManager = pieceManager;
//        pieceManager.setTask( this);
//        this.metadataPieceManager = metadataPieceManager;
//        metadataPieceManager.setTask( this);
//        this.peersConnectionManager = peersConnectionManager;
//        peersConnectionManager.setTask( this);
//
//    }

    public Task(String infoHash, File savePath) {
        this.metadataPieceManager = new MetadataPieceManager(this, infoHash, new File(savePath, infoHash + ".torrent"));
        this.infoHash = infoHash;
        this.pieceManager = new PieceManager(this, infoHash, savePath);
    }

    public Task(File torrentFile, File savePath) {
        this.metadataInfo = new MetadataInfo(torrentFile);
        this.infoHash = this.metadataInfo.getInfoHashHex();
        this.metadataPieceManager = new MetadataPieceManager(this, infoHash, new File(savePath, infoHash + ".torrent"));
        this.pieceManager = new PieceManager(this, infoHash, savePath);
        this.pieceManager.init(this.metadataInfo);
    }

    public void initPeerManager(TcpConnectionManager tcpConnectionManager) {

        this.peersConnectionManager = new PeersConnectionManager(this, tcpConnectionManager);

    }

    public void startFindPeer(DHTManager dhtManager) {
        queryPeerExecutor.submit(() -> {
            while (true) {
                dhtManager.queryPeers(infoHash);
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    break;
                }
            }
        });
        foundPeerExecutor.submit(() -> {
            while (true) {
                try {
                    Peer take = dhtManager.getFilePeersQueue(infoHash).take();
                    //TODO 判断是否要连接
                    peersConnectionManager.connectToPeer(take);
                } catch (InterruptedException e) {
                    break;
                }
            }
        });
    }


//
//    public Task(byte[] torrentFileBytes, File savePath) {
//
//    }
}
