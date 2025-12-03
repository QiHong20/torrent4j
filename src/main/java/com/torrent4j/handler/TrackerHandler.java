//package com.torrent4j.handler;
//
//import com.torrent4j.manager.TorrentConfig;
//import com.torrent4j.model.Metainfo;
//import com.torrent4j.utils.Bencoding;
//import lombok.extern.slf4j.Slf4j;
//
//import java.io.IOException;
//import java.io.UnsupportedEncodingException;
//import java.net.InetSocketAddress;
//import java.net.URI;
//import java.net.URLEncoder;
//import java.net.http.HttpClient;
//import java.net.http.HttpRequest;
//import java.net.http.HttpResponse;
//import java.nio.charset.StandardCharsets;
//import java.time.Duration;
//import java.util.ArrayList;
//import java.util.Collections;
//import java.util.List;
//import java.util.Map;
//
//@Slf4j
//public class TrackerHandler {
//    private static final HttpClient httpClient = HttpClient.newBuilder()
//            .connectTimeout(Duration.ofSeconds(10))
//            .build();
//
//    public List<InetSocketAddress> announce(Metainfo metainfo) {
//        try {
//            String trackerUrl = this.buildAnnounceUrl(metainfo);
//            log.info("trackerUrl is {}", trackerUrl);
//            HttpRequest request = HttpRequest.newBuilder()
//                    .uri(URI.create(trackerUrl))
//                    .timeout(Duration.ofSeconds(15))
//                    .build();
//
//            HttpResponse<byte[]> response = httpClient.send(request,
//                    HttpResponse.BodyHandlers.ofByteArray());
//
//            return this.parseTrackerResponse(response.body());
//
//        } catch (Exception e) {
//            System.err.println("Tracker通信失败: " + e.getMessage());
//            return Collections.emptyList();
//        }
//    }
//
//    private String buildAnnounceUrl(Metainfo metainfo) throws UnsupportedEncodingException {
//        String baseUrl = metainfo.getAnnounce();
//        String infoHash = URLEncoder.encode(
//                new String(metainfo.getInfoHash(), StandardCharsets.US_ASCII),
//                StandardCharsets.US_ASCII);
//
//        return baseUrl + "?" + String.join("&",
//                "info_hash=" + infoHash,
/// /                "info_hash=" + "DFC8C54717DD81921B4211A55F466DE9D273043C",
//                "peer_id=" + URLEncoder.encode(new String(TorrentConfig.getPeerId(), StandardCharsets.US_ASCII), StandardCharsets.US_ASCII),
//                "port="+ TorrentConfig.getPort(),
//                "uploaded=0",
//                "downloaded=0",
//                "left=" + metainfo.getTotalLength(),
//                "compact=1",
//                "event=started"
//        );
//    }
//
//    private List<InetSocketAddress> parseTrackerResponse(byte[] response) throws IOException {
//        Map<String, Object> dict = (Map<String, Object>) Bencoding.decode(response);
//
//        if (dict.containsKey("failure reason")) {
//            throw new IOException("Tracker错误: " + dict.get("failure reason"));
//        }
//
//        List<InetSocketAddress> peers = new ArrayList<>();
//
//        // 解析紧凑格式的peer列表
//        String peersCompact = (String) dict.get("peers");
//        byte[] peersData = peersCompact.getBytes(StandardCharsets.US_ASCII);
//
//        for (int i = 0; i < peersData.length; i += 6) {
//            String ip = String.format("%d.%d.%d.%d",
//                    peersData[i] & 0xFF, peersData[i + 1] & 0xFF,
//                    peersData[i + 2] & 0xFF, peersData[i + 3] & 0xFF);
//            int port = ((peersData[i + 4] & 0xFF) << 8) | (peersData[i + 5] & 0xFF);
//
//            peers.add(new InetSocketAddress(ip, port));
//        }
//
//        log.info("从Tracker获取到 {} 个peer:{}", peers.size(), peers.toString());
//        return peers;
//    }
//}
