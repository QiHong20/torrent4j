package com.torrent4j.dht.model;

import com.torrent4j.model.PeerExtendedSupportInfo;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import io.netty.util.concurrent.ScheduledFuture;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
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
    public static void initSession(Channel channel, Peer peer) {
        channel.attr(Keys.SESSION).set(peer);
//        ConnectionStats stats = new ConnectionStats();
//        stats.setConnectTime(System.currentTimeMillis());
//        channel.attr(Keys.STATS).set(stats);
        channel.attr(Keys.REMOTE_HAVE).set(new BitSet());
        channel.attr(Keys.LOCAL_HAVE).set(new BitSet());
        channel.attr(Keys.CHOKED_BY_PEER).set(true); // 默认被阻塞
        channel.attr(Keys.INTERESTED_BY_PEER).set(false);
        peer.setChannel(channel);
//        channel.attr(Keys.REQUEST_QUEUE).set(new ConcurrentLinkedQueue<>());

        //TODO 初始化peer
    }

    public static byte[] getInfoHash(Channel channel) {
        Peer peer = channel.attr(Keys.SESSION).get();
        return peer.getFileNodeId();
    }

    /**
     * 初始化支持的扩展
     *
     * @param extensionsBytes 扩展字节
     */
    public static void initExtensionSupport(Channel channel, byte[] extensionsBytes) {
        Peer peer = channel.attr(Keys.SESSION).get();
        peer.setPeerExtendedSupportInfo(new PeerExtendedSupportInfo(extensionsBytes));
    }

    /**
     * 是否支持metadata扩展 <br>
     * 参考资料 https://www.bittorrent.org/beps/bep_0010.html
     *
     */
    public static boolean isSupportMetadataExtension(Channel channel) {
        Peer peer = channel.attr(Keys.SESSION).get();
        if (peer.getPeerExtendedSupportInfo() == null) {
            return false;
        }
        return peer.getPeerExtendedSupportInfo().getSupportMetadataExtension();
    }

    /**
     * 处理Metadata握手消息
     */
    public static void handleMetadataHandShake(Channel channel, byte[] data) {
        BEncodeElement decode = BEncodeParser.decode(data);
        log.info("收到Metadata消息: ");
        Peer peer = getPeer(channel);

        // peer的metadata信息保存
        if (decode instanceof DictBEncodeElement dictBEncodeElement) {


            Integer e = BEncodeParser.getInt(dictBEncodeElement, "e");
            peer.getMetadataExtendInfo().setE(e);
            log.info("peer 加密类型={}", e);

            peer.getMetadataExtendInfo().setV(BEncodeParser.getString(dictBEncodeElement, "v", StandardCharsets.UTF_8));
            log.info("peer v={}", peer.getMetadataExtendInfo().getV());
            peer.getMetadataExtendInfo().setMetadataSize(BEncodeParser.getInt(dictBEncodeElement, "metadata_size"));

            log.info("peer metadata_size={}", peer.getMetadataExtendInfo().getMetadataSize());

            peer.getMetadataExtendInfo().setReqq(BEncodeParser.getInt(dictBEncodeElement, "reqq"));
            log.info("peer reqq={}", peer.getMetadataExtendInfo().getReqq());

            if (dictBEncodeElement.get("m") instanceof DictBEncodeElement mDictBEncodeElement) {

                peer.getMetadataExtendInfo().setUtMetadata(BEncodeParser.getInt(mDictBEncodeElement, "ut_metadata"));
                log.info("peer utMetadata={}", peer.getMetadataExtendInfo().getUtMetadata());

                peer.getMetadataExtendInfo().setUtPex(BEncodeParser.getInt(mDictBEncodeElement, "ut_pex"));
                log.info("peer utPex={}", peer.getMetadataExtendInfo().getUtPex());
            }
        }
    }

    public static Peer getPeer(Channel channel) {
        return channel.attr(Keys.SESSION).get();
    }

}
