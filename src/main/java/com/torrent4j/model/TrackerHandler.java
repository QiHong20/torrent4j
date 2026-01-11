package com.torrent4j.model;

import com.torrent4j.enums.TrackerConnectionMode;
import com.torrent4j.manager.TrackerManager;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
public class TrackerHandler {
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final TrackerManager trackerManager;

    public TrackerHandler(TrackerManager trackerManager) {
        this.trackerManager = trackerManager;
    }

    public void scrape(ScrapeRequest scrapeRequest) {
        try {
            Tracker tracker = scrapeRequest.getTracker();

            if (tracker == null) {
                return;
            }
            if (tracker.getConnectionMode() != TrackerConnectionMode.Http) {
                return;
            }

            String announce = tracker.getAddress();
            if (announce == null) {
                return;
            }
            String trackerUrl = this.buildScrapeUrl(scrapeRequest);
            log.debug("scaperUrl is {}", trackerUrl);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trackerUrl))
                    .timeout(Duration.ofSeconds(15))
                    .build();
            httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
                    .thenAccept(response -> {
                        trackerManager.onScrape(scrapeRequest, response.body());
                    });
//            HttpResponse<byte[]> response = httpClient.send(request,
//                    HttpResponse.BodyHandlers.ofByteArray());
//
//            return this.parseTrackerResponse(response.body());

        } catch (Exception e) {
            log.error("Tracker通信失败: {}", e.getMessage());
//            return Collections.emptyList();
        }
    }



    public void announce(AnnounceRequest announceRequest) {
        try {
            Tracker tracker = announceRequest.getTracker();

            if (tracker == null) {
                return;
            }
            if (tracker.getConnectionMode() != TrackerConnectionMode.Http) {
                return;
            }

            String announce = tracker.getAddress();
            if (announce == null) {
                return;
            }
            String trackerUrl = this.buildAnnounceUrl(announceRequest);
            log.debug("announceUrl is {}", trackerUrl);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trackerUrl))
                    .timeout(Duration.ofSeconds(15))
                    .build();
            byte[] infoHash = announceRequest.getInfoHash();
            httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
                    .thenAccept(response -> {
                        trackerManager.onAnnounce(tracker, infoHash, response.body());
                    });
//            HttpResponse<byte[]> response = httpClient.send(request,
//                    HttpResponse.BodyHandlers.ofByteArray());
//
//            return this.parseTrackerResponse(response.body());

        } catch (Exception e) {
            log.error("Tracker通信失败: {}", e.getMessage());
//            return Collections.emptyList();
        }
    }

    enum TrackerAnnounceEvent {
        STARTED,
        STOPPED,
        COMPLETED
    }

    private String buildScrapeUrl(ScrapeRequest scrapeRequest) {

//        announceUrl = "https://tracker.moeblog.cn:443/announce";

        String address = scrapeRequest.getTracker().getAddress();
        address = address.replace("announce", "scrape");

        String param = scrapeRequest.getInfoHash().stream().map(infoHash -> {
//            String infoHashItem = URLEncoder.encode(
//                    new String(infoHash, StandardCharsets.US_ASCII),
//                    StandardCharsets.US_ASCII);

//            String infoHashItem = ByteUtils.bytes2HexString(infoHash);
            String infoHashItem = UrlEncoder.encodeBytes(infoHash);

            return "info_hash=" + infoHashItem;
        }).collect(Collectors.joining("&"));
        return address + "?" + param;
    }

    private String buildAnnounceUrl(AnnounceRequest announceRequest) {

//        announceUrl = "https://tracker.moeblog.cn:443/announce";
        String infoHash = URLEncoder.encode(
                new String(announceRequest.getInfoHash(), StandardCharsets.US_ASCII),
                StandardCharsets.US_ASCII);

        return announceRequest.getTracker().getAddress() + "?" + String.join("&",
                "info_hash=" + infoHash,
                "peer_id=" + URLEncoder.encode(new String(announceRequest.getPeerId(), StandardCharsets.US_ASCII), StandardCharsets.US_ASCII),
                "port=" + announceRequest.getPort(),
                "uploaded=" + announceRequest.getUploaded(),
                "downloaded=" + announceRequest.getDownloaded(),
                "left=" + announceRequest.getLeft(),
                //紧凑
                "compact=1",
                "event=" + (announceRequest.getEvent() == TrackerAnnounceEvent.STARTED ? "started" : announceRequest.getEvent() == TrackerAnnounceEvent.STOPPED ? "stopped" : announceRequest.getEvent() == TrackerAnnounceEvent.COMPLETED ? "completed" : "")
        );
    }

    /**
     * 解析tracker 响应
     * https://wiki.theory.org/BitTorrentSpecification?spm=5176.28103460.0.0.3fe56308eyi143#Tracker_HTTP.2FHTTPS_Protocol
     */
    private List<InetSocketAddress> parseTrackerResponse(byte[] response) throws IOException {
        log.info("Tracker响应: {}", new String(response, StandardCharsets.UTF_8));
        BEncodeElement decode = BEncodeParser.decode(response);
        List<InetSocketAddress> peers = new ArrayList<>();
        if (decode instanceof DictBEncodeElement dict) {
            if (dict.containsKey("failure reason")) {
                throw new IOException("Tracker错误: " + dict.get("failure reason"));
            }


            // 解析紧凑格式的 peer列表
            byte[] peersData = BEncodeParser.getBytes(dict, "peers");

            for (int i = 0; i < peersData.length; i += 6) {
                String ip = String.format("%d.%d.%d.%d",
                        peersData[i] & 0xFF, peersData[i + 1] & 0xFF,
                        peersData[i + 2] & 0xFF, peersData[i + 3] & 0xFF);
                int port = ((peersData[i + 4] & 0xFF) << 8) | (peersData[i + 5] & 0xFF);

                peers.add(new InetSocketAddress(ip, port));
            }

            log.info("从Tracker获取到 {} 个peer:{}", peers.size(), peers.toString());

        }

        return peers;
    }

//    public static void main(String[] args) {
//        MetadataInfo metadataInfo = new MetadataInfo(new File("D://ubuntu-19.10-desktop-amd64.torrent"));
//
//        TrackerHandler trackerHandler = new TrackerHandler();
//        trackerHandler.announce(metadataInfo, metadataInfo.totalSize(), 6881);
//
//    }


    public static class UrlEncoder {
        // 安全字符：0-9, a-z, A-Z, '-', '.', '_', '～'
        private static boolean isUnreserved(int b) {
            return (b >= '0' && b <= '9') ||
                    (b >= 'a' && b <= 'z') ||
                    (b >= 'A' && b <= 'Z') ||
                    b == '-' || b == '.' || b == '_' || b == '～';
        }

        /**
         * 将原始字节数组按 BitTorrent 规范进行 URL 编码
         */
        public static String encodeBytes(byte[] data) {
            StringBuilder sb = new StringBuilder();
            for (byte b : data) {
                int unsigned = b & 0xFF; // 转为 0～255
                if (isUnreserved(unsigned)) {
                    sb.append((char) unsigned);
                } else {
                    sb.append(String.format("%%%02X", unsigned)); // 大写十六进制
                }
            }
            return sb.toString();
        }
    }
}
