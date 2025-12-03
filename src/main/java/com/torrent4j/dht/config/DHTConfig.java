package com.torrent4j.dht.config;

import lombok.Data;

@Data
public class DHTConfig {
    private int k = 20; // K桶大小
    private int alpha = 3; // 并发度
    private int refreshInterval = 3600; // 刷新间隔(秒)
    private int storageExpiration = 86400; // 存储过期时间(秒)
    private int maxPeersPerHash = 100; // 每个infohash最大peer数
    private boolean enableIPv6 = false;
    private int timeout = 5000; // RPC超时(毫秒)
    private int maxRetries = 2; // 最大重试次数
}
