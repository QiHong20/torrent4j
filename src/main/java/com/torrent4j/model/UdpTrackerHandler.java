package com.torrent4j.model;

import com.torrent4j.enums.TrackerConnectionMode;
import com.torrent4j.enums.TrackerState;
import com.torrent4j.manager.TrackerManager;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.socket.DatagramPacket;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.Random;

@Slf4j
public class UdpTrackerHandler {
    private final TrackerManager trackerManager;


    public UdpTrackerHandler(TrackerManager trackerManager) {
        this.trackerManager = trackerManager;
    }

    public Channel getChannel() {
        return trackerManager.getTaskManager().getUdpServer().getChannel();
    }

    public void connect(TrackerConnectRequest trackerScrapeRequest) {
        try {
            Tracker tracker = trackerScrapeRequest.getTracker();

            if (tracker == null) {
                return;
            }
            if (tracker.getConnectionMode() != TrackerConnectionMode.Udp) {
                return;
            }


            String announce = tracker.getAddress();
            if (announce == null) {
                return;
            }
            ByteBuf byteBuf = this.buildConnectByteBuf(tracker);
//            DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress("tracker.opentrackr.org", 1337));
//            DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress("open.stealth.si", 80));
//            DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress("93.158.213.92", 1337));

            //截取udp地址
//            String[] parts = announce.split(":");
//            String host = parts[0].substring(parts[0].indexOf("//") + 2);
//            int port = Integer.parseInt(parts[1]);
            DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress(tracker.getHost(), tracker.getPort()));

            writeAndFlush(packet);
        } catch (Exception e) {
            log.error("Tracker通信失败: {}", e.getMessage());
        }

    }

    private void writeAndFlush(DatagramPacket packet) {
        getChannel().writeAndFlush(packet);

    }

    private ByteBuf buildConnectByteBuf(Tracker tracker) {
        ByteBuf byteBuf = Unpooled.buffer();
        byteBuf.writeBytes(new byte[]{0x00, 0x00, 0x04, 0x17, 0x27, 0x10, 0x19, (byte) 0x80});
        int transactionId = new Random().nextInt();
        // Action: 0 for connect
        byteBuf.writeInt(0);
        byteBuf.writeInt(transactionId);
        tracker.setState(TrackerState.CONNECTING);
        tracker.setTransactionId(transactionId);
        return byteBuf;
    }
//
//    public void scrape(TrackerScrapeRequest trackerScrapeRequest) {
//        try {
//            Tracker tracker = trackerScrapeRequest.getTracker();
//
//            if (tracker == null) {
//                return;
//            }
//            if (tracker.getConnectionMode() != TrackerConnectionMode.Udp) {
//                return;
//            }
//            if (tracker.getConnectionId() == null) {
//                log.error("Tracker {} 没有连接id，无法scrape", tracker.getAddress());
//                return;
//            }
//
//            String announce = tracker.getAddress();
//            if (announce == null) {
//                return;
//            }
//            String trackerUrl = this.buildScrapeUrl(trackerScrapeRequest);
//            log.debug("scaperUrl is {}", trackerUrl);
//            HttpRequest request = HttpRequest.newBuilder()
//                    .uri(URI.create(trackerUrl))
//                    .timeout(Duration.ofSeconds(15))
//                    .build();
//
//            channel.writeAndFlush()
//
//            httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
//                    .thenAccept(response -> {
//                        trackerManager.onScrape(trackerScrapeRequest, response.body());
//                    });
//
//        } catch (Exception e) {
//            log.error("Tracker通信失败: {}", e.getMessage());
////            return Collections.emptyList();
//        }
//    }


//    public void announce(AnnounceRequest announceRequest) {
//        try {
//            Tracker tracker = announceRequest.getTracker();
//
//            if (tracker == null) {
//                return;
//            }
//            if (tracker.getConnectionMode() != TrackerConnectionMode.Http) {
//                return;
//            }
//
//            String announce = tracker.getAddress();
//            if (announce == null) {
//                return;
//            }
//            String trackerUrl = this.buildAnnounceUrl(announceRequest);
//            log.debug("announceUrl is {}", trackerUrl);
//            HttpRequest request = HttpRequest.newBuilder()
//                    .uri(URI.create(trackerUrl))
//                    .timeout(Duration.ofSeconds(15))
//                    .build();
//            byte[] infoHash = announceRequest.getInfoHash();
//            httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
//                    .thenAccept(response -> {
//                        trackerManager.onAnnounce(tracker, infoHash, response.body());
//                    });
//
//
//        } catch (Exception e) {
//            log.error("Tracker通信失败: {}", e.getMessage());
////            return Collections.emptyList();
//        }
//    }

}
