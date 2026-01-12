package com.torrent4j.utils;

import com.torrent4j.enums.TrackerState;
import com.torrent4j.model.AnnounceRequest;
import com.torrent4j.model.Tracker;
import com.torrent4j.model.TrackerScrapeRequest;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import java.util.Random;

public class TrackerEncoder {
    public static ByteBuf buildScrapeByteBuf(TrackerScrapeRequest trackerScrapeRequest, int transactionId) {
        Tracker tracker = trackerScrapeRequest.getTracker();

        ByteBuf byteBuf = Unpooled.buffer();
        byteBuf.writeBytes(tracker.getConnectionId());

        // Action: 2 for scrape
        byteBuf.writeInt(2);
        byteBuf.writeInt(transactionId);
        for (byte[] infoHash : trackerScrapeRequest.getInfoHash()) {
            byteBuf.writeBytes(infoHash);
        }

        return byteBuf;
    }

    public static ByteBuf buildAnnounceByteBuf(AnnounceRequest announceRequest) {
        Tracker tracker = announceRequest.getTracker();
        ByteBuf byteBuf = Unpooled.buffer(8 + 4 + 4 + 20 + 20 + 8 + 8 + 4 + 4 + 4 + 4 + 2);
        int transactionId = new Random().nextInt();
        byteBuf.writeBytes(tracker.getConnectionId());
        // Action: 1 for announce
        byteBuf.writeInt(1);
        byteBuf.writeInt(transactionId);
        byteBuf.writeBytes(announceRequest.getInfoHash());
        byteBuf.writeBytes(announceRequest.getPeerId());
        byteBuf.writeLong(announceRequest.getDownloaded());
        byteBuf.writeLong(announceRequest.getLeft());
        byteBuf.writeLong(announceRequest.getUploaded());
        byteBuf.writeInt(announceRequest.getEvent().getType());
        byteBuf.writeInt(0);
        byteBuf.writeInt(0);
        byteBuf.writeInt(-1);
        byteBuf.writeShort(tracker.getPort());
        tracker.setTransactionId(transactionId);
        return byteBuf;
    }

    public static ByteBuf buildConnectByteBuf(Tracker tracker) {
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
}
