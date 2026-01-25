package com.torrent4j.model;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.model.message.send.TorrentHaveMessage;
import com.torrent4j.model.message.send.TorrentKeepAliveMessage;
import com.torrent4j.model.message.send.TorrentMessage;
import com.torrent4j.model.message.send.TorrentMetadataUtPexMessage;
import com.torrent4j.server.message.PeerMessage;
import com.torrent4j.utils.NetUtils;
import com.torrent4j.utils.NettyUtils;
import com.torrent4j.utils.TorrentUtils;
import io.netty.channel.Channel;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.BitSet;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
public class PeerSession {

    @Getter
    private final Peer peer;

    @Getter
    private final ConnectionRole connectionRole;

    /**
     * 本机的状态
     */
    @Getter
    public final PeerSessionInfo mySessionInfo = new PeerSessionInfo();

//    /**
//     * 是否已发送握手信息
//     */
//    public final AtomicBoolean isHandShakeSent = new AtomicBoolean(false);
//    public final AtomicBoolean isHandShakeReceived = new AtomicBoolean(false);
    /**
     * 是否已发送metadata握手信息
     */
    public final AtomicBoolean isMetadataHandShakeSent = new AtomicBoolean(false);
    public final AtomicBoolean isMetadataHandShakeReceived = new AtomicBoolean(false);


    /**
     * 已下载的字节数 从对面下载的
     */
    @Getter
    private final AtomicLong downloaded = new AtomicLong(0);
    /**
     * 上传的字节数  上传给对面的
     */
    @Getter
    private final AtomicLong uploaded = new AtomicLong(0);
    /**
     * bitfield 一般为空，只有在metadataInfo不存在时，会临时缓存在peer节点中
     */
    @Setter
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
    public final PeerSessionInfo peerSessionInfo = new PeerSessionInfo();

    /**
     * 该 peer已有的分片
     */
    public BitSet havePieces;

    /**
     * 该peer拥有的piece向 piece对象同步的数量
     */
    private BitSet havePiecesCounterToPiece;
    /**
     * 该 peer允许 fast的分片
     */
    @Getter
    public BitSet allowFastPieces;

    /**
     * 网络交互连接
     */
    @Getter
    private final Channel channel;

    private AtomicBoolean isClosed = new AtomicBoolean(false);

    /**
     * 当前正在请求的pieceIndex+blockIndex的请求时间
     * 15秒则清除
     */
    public ConcurrentHashMap<String, Long> pieceBlockRequestTimestampMap = new ConcurrentHashMap<>();


    /**
     * 是否发送过 fast扩展消息
     */
    public AtomicBoolean isSendFastMessage = new AtomicBoolean(false);
    public AtomicBoolean isSendBitFieldMessage = new AtomicBoolean(false);

    private long lastSendHeartBeatTime = 0;

    /**
     * 上一次发送的 utPex时间
     */
    private long lastSendUtPexTime = 0;

    /**
     * 上一次的活动时间
     */
    private long lastActiveTime = System.currentTimeMillis();

    @Getter
    private final ConnectionMode connectionMode;

    @Getter
    private final PeerMessageEncryption peerMessageEncryption;


    /**
     * 正在请求的分片
     */
    private final LinkedBlockingQueue<PendingPieceRequest> pendingRequestQueue = new LinkedBlockingQueue<>(100);


    public PeerSession(Peer peer, Channel channel, PeerMessageEncryption peerMessageEncryption, ConnectionRole connectionRole) {
        this.peer = peer;
        this.channel = channel;
        this.connectionRole = connectionRole;

        if (NettyUtils.isTcp(channel)) {
            connectionMode = ConnectionMode.TCP;
        } else {
            connectionMode = ConnectionMode.UTP;
        }
        this.peerMessageEncryption = peerMessageEncryption;
        startTimer();
    }

    public void updateActiveTime() {
        this.lastActiveTime = System.currentTimeMillis();
    }

    public void write(TorrentMessage data) {
        channel.write(new PeerMessage(peer, data, channel));
    }

    /**
     * 是否上报过当前piece存在（上报给Piece对象
     */
    public boolean isUploadPieceHave(int pieceIndex) {
        if (this.havePiecesCounterToPiece == null) {
            return false;
        }
        return this.havePiecesCounterToPiece.get(pieceIndex);
    }

    public void clearIsUploadHavePiece() {
        this.havePiecesCounterToPiece = null;
    }


    /**
     * 设置定时任务
     */
    public void startTimer() {
        new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(15000);
                } catch (InterruptedException e) {
                    return;
                }

                if (!peer.getPieceManager().isVerified()) {
                    continue;
                }

                if (!isMetadataHandShakeDone()) {
                    continue;
                }

                if (!channel.isActive()) {
                    log.debug("peer:{}连接已关闭", peer.getIpPort());
                    return;
                }

                if (isClosed.get()) {
                    log.debug("peer:{}连接已关闭", peer.getIpPort());
                    return;
                }

                //五分钟未响应，断开连接
                if (System.currentTimeMillis() - lastActiveTime > 60 * 1000 * 5) {
                    log.debug("peer:{}连接超时断开连接", peer.getIpPort());
                    peer.closeConnection();
                    return;
                }

                if ((System.currentTimeMillis() - lastSendHeartBeatTime) > 60 * 1000) {
                    lastSendHeartBeatTime = System.currentTimeMillis();
                    write(new TorrentKeepAliveMessage(peer));
                    log.debug("发送 peer:{}心跳", peer.getIpPort());
                }
                PieceManager pieceManager = peer.getPieceManager();
                if (peer.getTask().getTaskManager().isEnableUtPex() && peer.isMetadataHandShakeDone() && peer.getMetadataExtendInfo().getUtPex() != null) {
                    if ((System.currentTimeMillis() - lastSendUtPexTime) > 60 * 1000) {
                        //一分钟发送一次 utPex消息
                        lastSendUtPexTime = System.currentTimeMillis();
                        // 发送utPex消息
                        List<UtPexNode> utPexNodeList = peer.getTask().getTaskPeersManager().getUtPexNodeList();
                        //排除自身
                        utPexNodeList = utPexNodeList.stream().filter(utPexNode -> !NetUtils.equals(peer.getIpPort(), utPexNode.getIpPort())).collect(Collectors.toList());
                        write(new TorrentMetadataUtPexMessage(peer, utPexNodeList));
                    }
                }
                if (!this.getMySessionInfo().getIsChoked()) {
                    // 随机发送一个 have 消息
                    Integer pieceIndex = pieceManager.getOneNotHavePieceIndex(peer);
                    if (pieceIndex != null) {
//                    log.debug("发送peer:{},have: {}", peer.getIpPort(), pieceIndex);
                        write(new TorrentHaveMessage(peer, pieceIndex));
                    }
                }


                //检测是否需要获取。
                peer.requestMorePiece();
                peer.flush();
            }

        }).start();


    }

    public synchronized void initHavePieces() {
        if (havePieces != null) {
            return;
        }

        if (peer.getMetadataInfo() == null) {
            return;
        }
        int pieceCount = peer.getPieceManager().getMetadataInfo().getPieceCount();
        if (fastExtendedInfo.getHaveAll()) {

            havePieces = new BitSet(pieceCount);
            havePiecesCounterToPiece = new BitSet(pieceCount);
            havePieces.set(0, pieceCount);
        } else if (fastExtendedInfo.getHaveNone()) {
            havePieces = new BitSet(pieceCount);
            havePiecesCounterToPiece = new BitSet(pieceCount);
        } else if (bitfield != null) {
            havePieces = TorrentUtils.getBitSet(bitfield, pieceCount);
            havePiecesCounterToPiece = new BitSet(pieceCount);

        }
        if (havePieces != null) {
            if (getPeer().getTask().getTaskManager().printPeerMessageLog()) {
                log.debug("初始化peer：{} 拥有的分片结束  总 Piece 数={}, 拥有 Piece 数={} ，拥有的piece列表:{}", peer.getIpPort(), pieceCount,
                        havePieces.cardinality(),
                        TorrentUtils.getHavePieceList(havePieces).stream().map(Object::toString).collect(Collectors.joining(","))

                );
            }
            for (int i = 0; i < this.peer.getMetadataInfo().getPieceCount(); i++) {
                if (havePieces.get(i)) {
                    this.markPieceAvailable(i);
                }
            }
            //初始化成功
            //复制一个fast pieces
            this.allowFastPieces = new BitSet(this.havePieces.length());
        }

        bitfield = null;


    }

    /**
     * 标记该节点那个个piece已经完成（可以下载）
     * haveAll 和bitField 应该只累计一次
     *
     * @param pieceIndex pieceIndex
     */
    public synchronized void markPieceAvailable(int pieceIndex) {
//        log.debug("peer:{},标记分片 {} 为可用", peer.getIpPort(), pieceIndex);
        if (havePiecesCounterToPiece == null) {
            return;
        }
        if (havePieces != null && !fastExtendedInfo.getHaveAll() && !havePiecesCounterToPiece.get(pieceIndex)) {
            havePieces.set(pieceIndex);
            peer.getPieceManager().onPieceExist(pieceIndex);
            havePiecesCounterToPiece.set(pieceIndex);
        }
    }

    public void onAllowFast(int pieceIndex) {
        if (allowFastPieces == null) {
            return;
        }
        allowFastPieces.set(pieceIndex);
    }


    public void setClosed(boolean closed) {

        this.isClosed.set(closed);
    }


    public double getProgress() {
        if (havePieces == null) {
            return 0.0d;
        }
        if (peer.getPieceManager().getMetadataInfo() == null) {
            return 0.0d;
        }
        return havePieces.cardinality() * 1.0d / peer.getPieceManager().getMetadataInfo().getPieceCount();

    }

    public boolean isMetadataHandShakeDone() {
        return this.isMetadataHandShakeSent.get() && this.isMetadataHandShakeReceived.get();
    }

    public void addPendingBlockRequest(int pieceIndex, int blockOffset, int blockLength) {
        this.pendingRequestQueue.offer(new PendingPieceRequest(pieceIndex, blockOffset, blockLength));
        peer.getTask().scheduleNow();
    }

    public PendingPieceRequest takePendingRequest() {
        return this.pendingRequestQueue.poll();
    }

    public int getPendingRequestCount() {
        return this.pendingRequestQueue.size();
    }
}
