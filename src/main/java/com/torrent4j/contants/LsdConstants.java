package com.torrent4j.contants;

import java.net.InetSocketAddress;
import java.util.Random;

/**
 * LSD 协议常量（符合 BEP-14 规范）
 */
public class LsdConstants {
    // LSD 组播地址 + 端口（IPv4）
    public static final String LSD_MULTICAST_IP = "239.192.152.143";
    public static final int LSD_MULTICAST_PORT = 6771;
    public static final InetSocketAddress LSD_MULTICAST_ADDRESS = new InetSocketAddress(LSD_MULTICAST_IP, LSD_MULTICAST_PORT);

    // 组播 TTL（BEP-14 建议大于1）
    public static final int MULTICAST_TTL = 2;

    // 广播频率（5分钟，单位毫秒）
    public static final long ANNOUNCE_INTERVAL = 5 * 60 * 1000L;

    public static final String cookie = new Random().nextInt(0x7fffffff) + "";

}
