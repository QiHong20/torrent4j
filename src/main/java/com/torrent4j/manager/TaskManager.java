package com.torrent4j.manager;

import com.torrent4j.dht.DHTManager;
import com.torrent4j.enums.TorrentStatus;
import com.torrent4j.model.TorrentHandle;

import java.util.concurrent.ConcurrentHashMap;

public class TaskManager {
    // 主任务映射: info_hash -> TorrentHandle
    private   final ConcurrentHashMap<String, TorrentHandle> tasks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, PieceManager> pieceManagers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, MetadataPieceManager> metadataPieceManagerss = new ConcurrentHashMap<>();

    /**
     * DHT实例
     */
    private final DHTManager dhtManager;

    //任务列表


    public TaskManager(int port) {
        this.dhtManager = new DHTManager(port,this);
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
    public TorrentHandle addMagnetUrl(String magnetUrl, String savePath) {
        //暂时忽略tracker相关
        //获取任务infoHash
        String infoHash = getMagnetInfoHash(magnetUrl);
        TorrentHandle torrentHandle = new TorrentHandle(magnetUrl, TorrentStatus.DOWNLOADING_METADATA);
        this.tasks.put(infoHash, torrentHandle);
        this.dhtManager.addInfoHash(infoHash);
        return torrentHandle;
    }

    private static String getMagnetInfoHash(String magnetUrl) {
        return magnetUrl.substring(magnetUrl.indexOf("btih:") + 5, magnetUrl.indexOf("btih:") + 45);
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
