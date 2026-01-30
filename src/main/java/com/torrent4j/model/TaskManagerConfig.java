package com.torrent4j.model;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.ServerEncryptionMode;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.io.File;

@Accessors(chain = true)
public class TaskManagerConfig {
    /**
     * DHT路由表缓存文件
     */
    @Getter
    @Setter
    private File dhtRouteTableCache;

    /**
     * 任务缓存目录<br>
     * 缓存任务torrent文件，缓存任务resume文件
     */
    @Getter
    @Setter
    private File taskCachePath;
    /**
     * Peer同时并发请求Block的基础数量（动态调整的基准值）
     */
    @Getter
    @Setter
    private Integer peerBaseConcurrentBlockRequests = 4;

    @Getter
    @Setter
    private LogConfig logConfig;
    /**
     * 是否启用utPex功能（peer间的peer交换
     */
    @Getter
    @Setter
    private boolean enableUtPex = true;
    /**
     * 是否启用本地服务发现<br>
     * <a href="https://www.bittorrent.org/beps/bep_0014.html">参考文档</a>
     */
    @Getter
    @Setter
    private boolean enableLsd = true;
    /**
     * 是否启用tracker功能
     */
    @Getter
    @Setter
    private boolean enableTracker = true;

    /**
     * 是否启用DHT功能
     */
    @Getter
    @Setter
    private boolean enableDht = true;
    /**
     * 是否保存peer交互记录（用于调试）
     */
    @Getter
    @Setter
    private boolean enableSavePeerInteractionLog = false;

    /**
     * 最大上传限速
     */
    @Getter
    @Setter
    private long maxUploadLimit = -1;

    /**
     * 最大下载限速
     */
    @Getter
    @Setter
    private long maxDownloadLimit = -1;

    /**
     * 加密模式
     */
    @Getter
    @Setter
    private ServerEncryptionMode serverEncryptionMode = ServerEncryptionMode.WHATEVER;

    /**
     * 连接模式
     */
    @Getter
    @Setter
    private ConnectionMode connectionMode = ConnectionMode.UTP_TCP;

    @Data
    public static class LogConfig {
        /**
         * 是否打印日志
         */
        private boolean enable = true;
        /**
         * 是否打印utp相关日志
         */
        private boolean enableUtp = false;
        /**
         * 是否打印mse加密相关日志
         */
        private boolean enableMse = false;
        /**
         * 本地服务发现相关日志
         */
        private boolean enableLsd = false;
        /**
         * 是否打印dht相关日志
         */
        private boolean enableDht = false;
        /**
         * 是否打印tracker相关日志
         */
        private boolean enableTracker = false;
        /**
         * 是否打印peer交互记录日志
         */
        private boolean enablePeerMessage = true;

//        /**
//         * 是否打印mse加密相关日志
//         */
//        private boolean enableMse=false;

    }

    public static TaskManagerConfig defaultConfig() {
        TaskManagerConfig taskManagerConfig = new TaskManagerConfig();
        taskManagerConfig.setDhtRouteTableCache(new File("dht-route-table.cache"));
        taskManagerConfig.setTaskCachePath(new File("cache"));
        taskManagerConfig.setLogConfig(new LogConfig());
        return taskManagerConfig;
    }
}
