package com.torrent4j.manager;

import com.torrent4j.dht.DHTManager;
import com.torrent4j.enums.TorrentStatus;
import com.torrent4j.model.Task;
import com.torrent4j.model.TorrentHandle;
import lombok.Getter;

import java.io.File;
import java.util.concurrent.ConcurrentHashMap;

public class TaskManager {
    // 主任务映射: info_hash -> Task
    private final ConcurrentHashMap<String, Task> tasks = new ConcurrentHashMap<>();
    // piece管理器映射: info_hash -> PieceManager
    private final ConcurrentHashMap<String, PieceManager> pieceManagers = new ConcurrentHashMap<>();
    // 元数据piece管理器映射: info_hash -> MetadataPieceManager
    private final ConcurrentHashMap<String, MetadataPieceManager> metadataPieceManagers = new ConcurrentHashMap<>();


    @Getter
    private final TcpConnectionManager tcpConnectionManager;
    private final int port;

    /**
     * DHT实例
     */
    private final DHTManager dhtManager;

    public TaskManager(int port) {
        this.port = port;
        this.dhtManager = new DHTManager(port, this);
        this.tcpConnectionManager = new TcpConnectionManager(dhtManager.getNodeId(), port);
        this.tcpConnectionManager.start();

        //启动dht网络
        dhtManager.start();
    }

    /**
     * 添加磁力链接<br>
     * 参考资料 https://wiki.pulsedmedia.com/index.php/Magnet_URI_scheme
     *
     * @param magnetUrl 磁力链接
     * @param savePath  保存位置
     */
    public TorrentHandle addMagnetUrl(String magnetUrl, File savePath) {
        //暂时忽略tracker相关
        //获取任务infoHash
        String infoHash = getMagnetInfoHash(magnetUrl);
        TorrentHandle torrentHandle = new TorrentHandle(magnetUrl, TorrentStatus.DOWNLOADING_METADATA);
        MetadataPieceManager metadataPieceManager = new MetadataPieceManager( infoHash, new File(savePath, infoHash + ".torrent"));
        PieceManager pieceManager = new PieceManager(infoHash, savePath);
        PeersConnectionManager peersConnectionManager = new PeersConnectionManager(dhtManager.getNodeId(), this.port, this.tcpConnectionManager);
        Task task = new Task(infoHash, pieceManager, metadataPieceManager, peersConnectionManager);
        this.tasks.put(infoHash, task);
        this.pieceManagers.put(infoHash, pieceManager);
        this.metadataPieceManagers.put(infoHash, metadataPieceManager);
        this.dhtManager.addInfoHash(infoHash);
        return torrentHandle;
    }

    /**
     * 从本地文件中恢复任务
     *
     * @param resumeFilePath 恢复文件路径
     */
    public TorrentHandle resumeTask(String resumeFilePath) {
        //TODO
        return null;
    }


    private static String getMagnetInfoHash(String magnetUrl) {
        return magnetUrl.substring(magnetUrl.indexOf("btih:") + 5, magnetUrl.indexOf("btih:") + 45);
    }

    public PieceManager getPieceManager(String infoHash) {
        return this.pieceManagers.get(infoHash);
    }

    public MetadataPieceManager getMetadataPieceManager(String infoHash) {
        return this.metadataPieceManagers.get(infoHash);
    }


//    public void removeTorrent(TorrentHandle handle);
//    public void pause(TorrentHandle handle);
//    public void resume(TorrentHandle handle);
//
//    // 2. 状态获取
//    public TorrentStatus getStatus(TorrentHandle handle);
//    public List<TorrentHandle> getTorrents();
//
//    // 3. 配置管理
//    public void setDownloadLimit(int kbps){
//
//    }
//    public void setUploadLimit(int kbps);
//    public void setMaxConnections(int count);
//
//    // 4. DHT支持
//    public void enableDHT(boolean enable);
//    public void addDhtNode(String host, int port);
//
//    // 5. 文件操作
//    public void setFilePriority(TorrentHandle handle,
//                                int fileIndex, int priority);
}
