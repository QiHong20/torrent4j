package com.torrent4j.model;

import com.torrent4j.enums.TrackerConnectionMode;
import com.torrent4j.manager.TrackerManager;
import com.torrent4j.utils.TrackerEncoder;
import io.netty.buffer.ByteBuf;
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
            ByteBuf byteBuf = TrackerEncoder.buildConnectByteBuf(tracker);
            DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress(tracker.getHost(), tracker.getPort()));

            this.writeAndFlush(packet);
        } catch (Exception e) {
            log.error("Tracker通信失败: {}", e.getMessage());
        }

    }

    /**
     *
     * @return transactionId
     */
    public Integer scrape(TrackerScrapeRequest trackerScrapeRequest) {
        try {
            Tracker tracker = trackerScrapeRequest.getTracker();

            if (tracker == null) {
                return null;
            }
            if (tracker.getConnectionMode() != TrackerConnectionMode.Udp) {
                return null;
            }
            if (tracker.getConnectionId() == null) {
                log.error("Tracker {} 没有连接id，无法scrape", tracker.getAddress());
                return null;
            }

            String announce = tracker.getAddress();
            if (announce == null) {
                return null;
            }
            int transactionId = new Random().nextInt();
            ByteBuf byteBuf = TrackerEncoder.buildScrapeByteBuf(trackerScrapeRequest, transactionId);
            tracker.setTransactionId(transactionId);


            DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress(tracker.getHost(), tracker.getPort()));

            this.writeAndFlush(packet);
            return transactionId;


        } catch (Exception e) {
            log.error("Tracker通信失败: {}", e.getMessage());
//            return Collections.emptyList();
        }
    }

    /**
     *
     * @param announceRequest
     * @return transactionId
     */
    public Integer announce(AnnounceRequest announceRequest) {
        try {
            Tracker tracker = announceRequest.getTracker();

            if (tracker == null) {
                return null;
            }
            if (tracker.getConnectionMode() != TrackerConnectionMode.Udp) {
                return;
            }
            if (tracker.getConnectionId() == null) {
                log.error("Tracker {} 没有连接id，无法scrape", tracker.getAddress());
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


        } catch (Exception e) {
            log.error("Tracker通信失败: {}", e.getMessage());

        }
    }
    private void writeAndFlush(DatagramPacket packet) {
        getChannel().writeAndFlush(packet);

    }



}
