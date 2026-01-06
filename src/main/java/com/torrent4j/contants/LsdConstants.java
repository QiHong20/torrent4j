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

    /**
     * 构建 LSD 广播消息（符合 BEP-14 格式）
     *
     * @param port       本机BT监听端口
     * @param infoHashes 种子infohash列表（十六进制40位）
     * @param cookie     可选，用于过滤自己的广播
     * @return LSD广播文本
     */
    public static String buildLsdAnnounce(int port, String[] infoHashes, String cookie) {
        StringBuilder sb = new StringBuilder();
        // 固定开头
        sb.append("BT-SEARCH * HTTP/1.1\r\n");
        // Host头：必须是组播地址
        sb.append("Host: ").append(LSD_MULTICAST_IP).append(":").append(LSD_MULTICAST_PORT).append("\r\n");
        // Port头：本机BT监听端口
        sb.append("Port: ").append(port).append("\r\n");
        // Infohash头：支持多个
        for (String infoHash : infoHashes) {
            sb.append("Infohash: ").append(infoHash).append("\r\n");
        }
        // Cookie头（可选）
        if (cookie != null && !cookie.isEmpty()) {
            sb.append("cookie: ").append(cookie).append("\r\n");
        }
        // 结束符（两个空行）
        sb.append("\r\n\r\n");
        return sb.toString();
    }
}
