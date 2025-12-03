package com.torrent4j.manager;

import java.nio.charset.StandardCharsets;
import java.util.Random;

public class TorrentConfig {

    private static int port = 6883;

    private static byte[] peerId;


    public static byte[] getPeerId() {
        return peerId;
    }

    static {

        peerId = generatePeerId();
    }

    /**
     * https://www.bittorrent.org/beps/bep_0003.html
     *
     * @return
     */
    private static byte[] generatePeerId() {
        // 生成符合BitTorrent规范的peer id
        // 格式: -JT0001- + 随机字符 (总共20字节)
        // -JT = "Java Torrent" (你可以自定义)
        //peer_id
        //A string of length 20 which this downloader uses as its id. Each downloader generates its own id at random at the start of a new download. This value will also almost certainly have to be escaped.
        String clientId = "-JT0001-"; // 客户端标识
        Random random = new Random();
        byte[] randomBytes = new byte[12];
        random.nextBytes(randomBytes);

        byte[] peerId = new byte[20];
        System.arraycopy(clientId.getBytes(StandardCharsets.US_ASCII), 0, peerId, 0, 8);
        System.arraycopy(randomBytes, 0, peerId, 8, 12);
        return peerId;
    }

    public static int getPort() {
        return port;
    }
}
