package com.torrent4j.dht.model;

import com.torrent4j.utils.NettyUtils;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import io.netty.util.concurrent.ScheduledFuture;
import lombok.extern.slf4j.Slf4j;

import java.util.BitSet;

@Slf4j
public class PeerSessionManager {


    public static void setTimer(Channel channel, ScheduledFuture<?> timer) {
        channel.attr(Keys.SCHEDULED_FUTURE).set(timer);
    }

    public static ScheduledFuture getTimer(Channel channel) {
        return channel.attr(Keys.SCHEDULED_FUTURE).get();
    }

    // 定义所有会话相关的AttributeKey
    public static class Keys {
        public static final AttributeKey<Peer> SESSION =
                AttributeKey.valueOf("BT_SESSION");
        //        public static final AttributeKey<ConnectionStats> STATS =
//                AttributeKey.valueOf("CONNECTION_STATS");
        public static final AttributeKey<BitSet> REMOTE_HAVE =
                AttributeKey.valueOf("REMOTE_HAVE_PIECES");
        public static final AttributeKey<BitSet> LOCAL_HAVE =
                AttributeKey.valueOf("LOCAL_HAVE_PIECES");
        public static final AttributeKey<Boolean> CHOKED_BY_PEER =
                AttributeKey.valueOf("CHOKED_BY_PEER");
        public static final AttributeKey<Boolean> INTERESTED_BY_PEER =
                AttributeKey.valueOf("INTERESTED_BY_PEER");
        public static final AttributeKey<ScheduledFuture> SCHEDULED_FUTURE = AttributeKey.valueOf("SCHEDULED_FUTURE");
//        public static final AttributeKey<Queue<PieceRequest>> REQUEST_QUEUE =
//                AttributeKey.valueOf("REQUEST_QUEUE");
    }

    // 初始化新连接
    public static Peer initSession(Channel channel, Peer peer, PendingPeer pendingPeer) {
        if (NettyUtils.isTcp(channel)) {
            channel.attr(Keys.SESSION).set(peer);
            channel.attr(Keys.REMOTE_HAVE).set(new BitSet());
            channel.attr(Keys.LOCAL_HAVE).set(new BitSet());
            channel.attr(Keys.CHOKED_BY_PEER).set(true); // 默认被阻塞
            channel.attr(Keys.INTERESTED_BY_PEER).set(false);
        }
        // 初始化peer 会话
        peer.initSession(channel, pendingPeer);
        return peer;
    }


    public static Peer getPeer(Channel channel) {
        if (NettyUtils.isTcp(channel)) {
            return channel.attr(Keys.SESSION).get();
        }
        return null;
    }

    public static void clear(Channel channel) {
        if (channel != null) {
            channel.attr(Keys.SESSION).set(null);
        }
    }

}
