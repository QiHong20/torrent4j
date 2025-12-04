package com.torrent4j.dht.model;

import io.netty.channel.Channel;
import io.netty.util.AttributeKey;

import java.util.BitSet;

public class PeerSessionManager {




    // 定义所有会话相关的AttributeKey
    public static class Keys {
        public static final AttributeKey<PeerSession> SESSION =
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
//        public static final AttributeKey<Queue<PieceRequest>> REQUEST_QUEUE =
//                AttributeKey.valueOf("REQUEST_QUEUE");
    }

    // 初始化新连接
    public static void initSession(Channel channel, Peer peer) {
        PeerSession session = new PeerSession(peer);
        channel.attr(Keys.SESSION).set(session);

//        ConnectionStats stats = new ConnectionStats();
//        stats.setConnectTime(System.currentTimeMillis());
//        channel.attr(Keys.STATS).set(stats);

        channel.attr(Keys.REMOTE_HAVE).set(new BitSet());
        channel.attr(Keys.LOCAL_HAVE).set(new BitSet());
        channel.attr(Keys.CHOKED_BY_PEER).set(true); // 默认被阻塞
        channel.attr(Keys.INTERESTED_BY_PEER).set(false);
//        channel.attr(Keys.REQUEST_QUEUE).set(new ConcurrentLinkedQueue<>());
    }

    public static byte[] getInfoHash(Channel channel) {
        PeerSession peerSession = channel.attr(Keys.SESSION).get();
        return peerSession.getPeer().getFileNodeId();
    }

    /**
     * 初始化支持的扩展
     * @param extensionsBytes 扩展字节
     */
    public static void initExtensionSupport(Channel channel, byte[] extensionsBytes) {
        PeerSession peerSession = channel.attr(Keys.SESSION).get();
        peerSession.setPeerExtendedSupportInfo(new PeerSession.PeerExtendedSupportInfo(extensionsBytes));
    }

    /**
     * 是否支持metadata扩展 <br>
     * 参考资料 https://www.bittorrent.org/beps/bep_0010.html
     * @param channel
     */
    public static boolean isSupportMetadataExtension(Channel channel) {
        PeerSession peerSession = channel.attr(Keys.SESSION).get();
        if (peerSession.getPeerExtendedSupportInfo() == null) {
            return false;
        }
        return peerSession.getPeerExtendedSupportInfo().getSupportMetadataExtension();
    }

    public static PeerSession getPeerSession(Channel channel) {
        return channel.attr(Keys.SESSION).get();
    }

}
