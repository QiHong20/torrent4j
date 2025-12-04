package com.torrent4j.dht.contants;

public class DHTConstants {
    public static final String[] DHT_NODES = {
            // 1. Transmission项目维护（最稳定）
            "dht.transmissionbt.com:6881",

            // 2. μTorrent维护
            "router.utorrent.com:6881",
            "router.utorrent.com:6991",

            // 3. libtorrent维护
            "dht.libtorrent.org:25401",

            // 4. 其他知名节点
            "dht.aelitis.com:6881",        // Vuze/Azureus
            "router.bittorrent.com:6881",  // 官方BitTorrent
            "dht.btz.me:6881",
            "dht.dler.com:6881",          // 国内优化节点
            "dht.btfan.net:6881",
            "dht.transmissionbt.com:80",
            "dht.libtorrent.org:80",
            // 国际节点
            "dht01.transmissionbt.com:6881",
            "dht02.transmissionbt.com:6881",
            "dht03.transmissionbt.com:6881",
            "dht.anacrolix.link:42069",     // 新出现的节点
            "inferno.demonoid.is:3418",     // Demonoid的DHT

            // 国内友好节点（如果有）
            "dht.chinacache.net:6881",      // 网宿科技
            "dht.btchina.net:6881",         // 已关闭，但部分镜像还在

            // IPv6节点
            "router.silotis.us:6881",       // IPv6支持
            "dht.ipv6.btfan.net:6881"
    };
}
