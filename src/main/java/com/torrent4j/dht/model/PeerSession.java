package com.torrent4j.dht.model;

import com.torrent4j.manager.PieceManager;
import com.torrent4j.model.FastExtendedInfo;
import com.torrent4j.model.MetadataExtendInfo;
import com.torrent4j.model.PeerExtendedSupportInfo;
import com.torrent4j.model.PeerSessionInfo;
import com.torrent4j.utils.PeerMessageEncode;
import com.torrent4j.utp.manager.UtpConnectionManager;
import com.torrent4j.utp.model.UtpConnection;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.util.concurrent.ScheduledFuture;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.BitSet;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
public class PeerSession {

    @Getter
    private final Peer peer;


    @Getter
    private UtpConnection utpConnection;

    /**
     * 本机的状态
     */
    public final PeerSessionInfo mySessionInfo = new PeerSessionInfo();

    /**
     * 是否已发送握手信息
     */
    public final AtomicBoolean isHandShakeSent = new AtomicBoolean(false);
    public final AtomicBoolean isHandShakeReceived = new AtomicBoolean(false);
    /**
     * 是否已发送metadata握手信息
     */
    public final AtomicBoolean isMetadataHandShakeSent = new AtomicBoolean(false);
    public final AtomicBoolean isMetadataHandShakeReceived = new AtomicBoolean(false);

    /**
     * bitfield 一般为空，只有在metadataInfo不存在时，会临时缓存在peer节点中
     */
    public byte[] bitfield;


    /**
     * 该peer快速扩展的值
     * <a href="https://www.bittorrent.org/beps/bep_0006.html">参考资料</a>
     */
    public FastExtendedInfo fastExtendedInfo = new FastExtendedInfo();

    /**
     * 该节点的metadata扩展支持信息
     */
    public MetadataExtendInfo metadataExtendInfo = new MetadataExtendInfo();

    /**
     * 对方节点扩展支持信息
     */

    public PeerExtendedSupportInfo peerExtendedSupportInfo;
    /**
     * 对面的状态
     */
    @Getter
    private final PeerSessionInfo peerSessionInfo = new PeerSessionInfo();

    /**
     * 该peer已有的分片
     */
    public BitSet havePieces;

    /**
     * 连接的节点的id
     */
    @Setter
    @Getter
    private byte[] peerId;

    /**
     * 网络交互连接
     */
    @Getter
    private final Channel channel;

    /**
     * 当前正在请求的pieceIndex+blockIndex的请求时间
     * 15秒则清除
     */
    public ConcurrentHashMap<Long, Long> pieceBlockRequestTimestampMap = new ConcurrentHashMap<>();


    /**
     * 是否发送过fast扩展消息
     */
    public AtomicBoolean isSendFastMessage = new AtomicBoolean(false);
    public AtomicBoolean isSendBitFieldMessage = new AtomicBoolean(false);

    private long lastLifeTime = 0;

    public PeerSession(Peer peer, Channel channel) {
        this.peer = peer;
        this.channel = channel;

        startTimer();
    }

    /**
     * 初始化utp连接
     */
    public void initUtpConnection() {
        UtpConnectionManager utpConnectionManager = peer.getTask().getTaskManager().getUdpServer().getUtpConnectionManager();
        this.utpConnection = utpConnectionManager.getNewUtpConnection(peer.getIp(), peer.getPort());
    }

//public    void initUtpConnection(short connectionId) {
//
//    }

    /**
     * 设置定时任务
     */
    public void startTimer() {
        //添加定时任务。心跳及检测peer补充
        ScheduledFuture<?> timer = channel.eventLoop().scheduleAtFixedRate(() -> {

            if (!channel.isActive()) {
                log.debug("peer:{}连接已关闭", peer.getIp());
                PeerSessionManager.getTimer(channel).cancel(true);
                channel.close();
                return;

            }
            boolean isWrite = false;

            if ((System.currentTimeMillis() - lastLifeTime) > 60 * 1000) {
                lastLifeTime = System.currentTimeMillis();
                channel.write(PeerMessageEncode.createKeepAliveMessage());
                log.debug("发送 peer:{}心跳", peer.getIp());
                isWrite = true;
            }
            PieceManager pieceManager = peer.getPieceManager();

            //随机发送一个have
            Integer pieceIndex = pieceManager.getOneNotHavePieceIndex(peer);
            if (pieceIndex != null) {
                log.debug("发送peer :{},have: {}", peer.getIp(), pieceIndex);
                channel.write(PeerMessageEncode.createHaveMessage(pieceIndex));
                isWrite = true;
            }

            //检测是否需要获取。

            peer.checkPieceBlockRequestTimeout();
            List<ByteBuf> requestPieceMessages = peer.getPieceManager().getRequestPieceMessages(peer);
            peer.addRequestData(requestPieceMessages);
            boolean pushed = peer.requestMorePiece();


            if (!pushed && isWrite) {
                channel.flush();
            }


        }, 15, 15, TimeUnit.SECONDS);

        PeerSessionManager.setTimer(channel, timer);
    }


}
