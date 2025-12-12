package com.torrent4j.manager;

import com.torrent4j.dht.DHTManager;
import com.torrent4j.model.TorrentHandle;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
public class TaskManager {
    /**
     * task列表
     */
    private final ConcurrentHashMap<String, Task> tasks = new ConcurrentHashMap<>();
    /**
     * tcp 连接控制器 （peer都是tcp连接
     */
    @Getter
    private final TcpConnectionManager tcpConnectionManager;
    @Getter
    private final int port;
    /**
     * DHT实例
     */
    @Getter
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
        String infoHash = getMagnetInfoHash(magnetUrl).toUpperCase();

//        Task task = new Task(infoHash, pieceManager, metadataPieceManager, peersConnectionManager);
        Task task = new Task(this, infoHash, savePath);
        task.initPeerManager(tcpConnectionManager);
        this.tasks.put(infoHash, task);
        task.startFindPeer(this.dhtManager);
        return new TorrentHandle(task);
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


    public Task getTask(String infoHash) {
        return this.tasks.get(infoHash.toUpperCase());
    }

    /**
     * 获取磁力链接信息
     *
     * @param url     磁力链接
     * @param timeout 超时时间
     */
    public byte[] fetchMagnet(String url, int timeout) {
        try {

            //TODO
            return null;
        } catch (Exception e) {
            log.error("fetchMagnet error is ", e);
            return null;
        }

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
