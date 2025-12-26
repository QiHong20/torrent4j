package com.torrent4j.model;

import lombok.Getter;
import lombok.Setter;

import java.io.File;

public class TaskManagerConfig {
    /**
     * DHT路由表缓存文件
     */
    @Getter
    @Setter
    private File dhtRouteTableCache;

    @Getter
    @Setter
    private File torrentCache;
    /**
     * Peer同时并发请求Block的基础数量（动态调整的基准值）
     */
    @Getter
    @Setter
    private Integer peerBaseConcurrentBlockRequests = 16;

    public static TaskManagerConfig defaultConfig() {
        TaskManagerConfig taskManagerConfig = new TaskManagerConfig();
        taskManagerConfig.setDhtRouteTableCache(new File("dht-route-table.cache"));
        taskManagerConfig.setTorrentCache(new File("cache"));
        return taskManagerConfig;
    }
}
