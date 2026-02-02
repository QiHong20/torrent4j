package com.torrent4j.model;

import com.torrent4j.enums.*;
import com.torrent4j.manager.MetadataPieceManager;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.manager.Task;
import com.torrent4j.manager.event.*;
import com.torrent4j.model.message.receive.*;
import com.torrent4j.model.message.send.*;
import com.torrent4j.server.message.PeerMessage;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import io.netty.channel.Channel;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
public class Peer {
    /**
     * 传输的torrent的infoHash
     * TODO 所有peer共用同一个bytes,节省内存
     */
    @Getter
    private final byte[] fileNodeId;


    /**
     * 连接的节点的 id
     */
    @Setter
    @Getter
    private byte[] peerId;

    @Getter
    @Setter
    private String clientName;


    private final byte[] ipBytes;

    private final byte[] portBytes;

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
     * 从对面下载的速度
     */
    @Getter
    @Setter
    private long downloadSpeed = 0;
    /**
     * 上传给对面的速度
     */
    @Getter
    @Setter
    private long uploadSpeed = 0;
    @Getter
    @Setter
    private long lastSpeedSampleTime = 0;
    @Getter
    @Setter
    private long lastSampleDownloaded;
    @Getter
    @Setter
    private long lastSampleUploaded;
    /**
     * 上传给对面的速度 指数移动平均
     */
    @Getter
    @Setter
    private double ewmaUploadSpeed = 0.0;

    /**
     * 从对面下载的 指数移动平均（用于判断peer优先级
     */
    @Getter
    @Setter
    private double ewmaDownloadSpeed = 0.0;


    /**
     * 外部传进来的一个pieceManager(每个任务一个块管理器
     */
    @Getter
    @Setter
    private PieceManager pieceManager;

    /**
     * 外部传进来的一个metadataPieceManager(每个任务一个元数据块管理器)
     */
    @Getter
    @Setter
    private MetadataPieceManager metadataPieceManager;
    /**
     * 上一次接收时间
     */
    @Getter
    @Setter
    private Long lastReceiveTime;


//    /**
//     * 当前正在请求的piece
//     */
//    private Piece currentPiece;


    @Getter
    private final PeerHandler peerHandler;


    /**
     * 会话状态（每次重新连接会初始化该状态
     */
    @Getter
    private PeerSession session;

    private final AtomicInteger failedCount = new AtomicInteger(0);

    /**
     * 下一次允许重试连接的时间
     */
    private long nextAllowTime = 0;


    @Getter
    private final long connectionTime = System.currentTimeMillis();
    /**
     *
     */
    @Getter
    private final PeerSource source;


    /**
     * 交互记录（用于调试） (线程安全，多写，少读
     */
    @Getter
    private final BlockingQueue<InteractionLogItem> interactionLog = new LinkedBlockingQueue<>(1000);

    private final AtomicBoolean isRequestingPiece = new AtomicBoolean(false);


    private Peer(byte[] fileNodeId, PeerSource source, byte[] ipBytes, byte[] portBytes) {
        if (fileNodeId == null) {
            throw new RuntimeException("infoHash not be null");
        }
        this.fileNodeId = fileNodeId;
        this.ipBytes = ipBytes;
        this.source = source;
        this.portBytes = portBytes;
        this.peerHandler = new PeerHandler(this);
    }

    private Peer(byte[] fileNodeId, PeerSource source, String ip, int port) {
        this(fileNodeId, source, NetUtils.parseIpToBytes(ip), NetUtils.parsePortToBytes(port));
    }

    public static Peer from(PendingPeer pendingPeer) {
        return new Peer(pendingPeer.getFileNodeId(), pendingPeer.getSource(), pendingPeer.getIp(), pendingPeer.getPort());

    }

    public static Peer from(byte[] infoHashBytes, PeerSource source, String ip, int port) {
        return new Peer(infoHashBytes, source, ip, port);
    }


    public boolean isMetadataHandShakeDone() {
        if (session == null) {
            return false;
        }
        return session.isMetadataHandShakeDone();

    }

    public boolean isMetadataHandShakeSent() {
        return this.session.isMetadataHandShakeSent.get();
    }


    /**
     * 返回上传下载rate (贡献率)
     */
    public double getPeerShareRatio() {
        //downloaded = 已下载的字节数 从对面下载的
        //uploaded = 上传的字节数  上传给对面的
        return (downloaded.get() * 1.0) / (uploaded.get() + 1);
    }

    public String getIp() {
        return NetUtils.convertIp(ipBytes);
    }

    public Integer getPort() {
        return NetUtils.convertPort(portBytes);
    }

    public String getIpPort() {
        return NetUtils.convertIpPort(getIp(), getPort());
    }

    public void metadataHandShakeSent() {
        this.session.isMetadataHandShakeSent.set(true);
        if (isMetadataHandShakeDone()) {
            this.getTask().emitEvent(new PeerMetadataHandshakeSuccessEvent(this, getTask()));
        }
    }

    public void metadataHandShakeReceived() {
        this.session.isMetadataHandShakeReceived.set(true);
        if (isMetadataHandShakeDone()) {
            this.getTask().emitEvent(new PeerMetadataHandshakeSuccessEvent(this, getTask()));
        }
    }


    /**
     * 请求pieceBlock
     */
    public void onRequestPieceBlock(int pieceIndex, int blockIndex) {
//        log.debug("{} 设置正在下载分片,{}:{}", getIpPort(), pieceIndex, blockIndex);
        session.pieceBlockRequestTimestampMap.put(pieceIndex + ":" + blockIndex, System.currentTimeMillis());
        this.emitEvent(new BlockRequestedEvent(this, getTask(), pieceIndex, blockIndex));
    }


    /**
     * 请求 pieceBlock完成
     */
    public void onReceivedPieceBlock(int pieceIndex, int blockIndex, int blockLength) {
        this.setNotRequestPieceBlock(pieceIndex, blockIndex, "received");
        this.emitEvent(new BlockFinishedEvent(this, getTask(), pieceIndex, blockIndex));
        this.getTask().emitDownloadData(blockLength);
    }

    private void setNotRequestPieceBlock(int pieceIndex, int blockIndex, String reason) {
//        log.debug("{} 设置没有正在下载分片,{}:{},reason:{}", getIpPort(), pieceIndex, blockIndex, reason);
        if (session != null) {
            session.pieceBlockRequestTimestampMap.remove(pieceIndex + ":" + blockIndex);
        }
        pieceManager.onPeerBlockRemove(this, pieceIndex, blockIndex);

    }

    /**
     * 请求pieceBlock 被reject
     */
    public void onRejectPieceBlock(int pieceIndex, int blockIndex) {
        setNotRequestPieceBlock(pieceIndex, blockIndex, "reject");
    }


    public Task getTask() {
        return pieceManager.getTask();
    }

    public void checkPieceBlockRequestTimeout() {

        Set<Map.Entry<String, Long>> entries = session.pieceBlockRequestTimestampMap.entrySet();
        Iterator<Map.Entry<String, Long>> iterator = entries.iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Long> entry = iterator.next();
            long timestamp = entry.getValue();
            if (System.currentTimeMillis() - timestamp > 15 * 1000) {
                String[] split = entry.getKey().split(":");
                int pieceIndex = Integer.parseInt(split[0]);
                int blockIndex = Integer.parseInt(split[1]);
//                log.debug("{} 设置没有正在下载分片,{}:{},reason:{}", getIpPort(), pieceIndex, blockIndex, "timeout");
                pieceManager.onPeerBlockRemove(this, pieceIndex, blockIndex);
                iterator.remove();
            }
        }
    }

    public void clearPieceBlockRequest() {

        Set<Map.Entry<String, Long>> entries = session.pieceBlockRequestTimestampMap.entrySet();
        Iterator<Map.Entry<String, Long>> iterator = entries.iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Long> entry = iterator.next();
            String[] split = entry.getKey().split(":");
            int pieceIndex = Integer.parseInt(split[0]);
            int blockIndex = Integer.parseInt(split[1]);
//                log.debug("{} 设置没有正在下载分片,{}:{},reason:{}", getIpPort(), pieceIndex, blockIndex, "timeout");
            pieceManager.onPeerBlockRemove(this, pieceIndex, blockIndex);
            iterator.remove();
        }
    }

    /**
     * 获取该peer剩余能获取的数量
     * //TODO 考虑动态扩容
     */
    public int getRestPieceBlockRequestCount() {
        int size = getTask().getTaskManager().getPeerBaseConcurrentBlockRequests() - session.pieceBlockRequestTimestampMap.size();
        return Math.max(size, 0);
    }


    public int getRequestingPieceCount() {
        if (session == null) {
            return 0;
        }
        return session.pieceBlockRequestTimestampMap.size();
    }

    public MetadataInfo getMetadataInfo() {
        if (metadataPieceManager != null && metadataPieceManager.getMetadataInfo() != null) {
            return metadataPieceManager.getMetadataInfo();
        }

        if (pieceManager != null && pieceManager.getMetadataInfo() != null) {
            return pieceManager.getMetadataInfo();
        }
        return null;
    }


    public String toString() {
        return String.format("%s,infoHash:%s", getIpPort(), ByteUtils.bytes2HexString(fileNodeId));
    }

    /**
     * 发送 metadata扩展握手消息
     */
    private void sendMetadataHandshakeMessage() {
        if (isMetadataHandShakeSent()) {
            return;
        }
        //发送 metadata扩展信息
        if (!isSupportMetadataExtension()) {
            return;
        }
        // 发送 metadata扩展信息
        write(new TorrentMetadataHandshakeMessage(this));
        metadataHandShakeSent();
    }

    public boolean isSupportFastExtension() {
        if (session.peerExtendedSupportInfo == null) {
            return false;
        }
        return session.peerExtendedSupportInfo.getSupportFastExtension();
    }

    /**
     * 是否需要choke
     */
    private ChokeCondition chokeCondition() {
        if (session == null) {
            return ChokeCondition.CHOKED_NOT_READY;
        }
        //如果任务暂停 则choke
        if (getTask().isPaused() || getTask().isStopped()) {
            return ChokeCondition.CHOKED_NOT_READY;
        }

        //如果对方当前session的uploadad > 一个piece 且 对方仍然没有下载任何piece,则choke对方（吸血节点）
        if ((this.getUploaded().get() > this.getTask().getMetadataInfo().getPieceLength() * 2L)
                && this.getSession().havePieces.cardinality() <= 0) {
            log.debug("检测到吸血节点(上传速度大于2个piece,且未下载任何piece):{} choked", getIpPort());
            return ChokeCondition.CHOKED_LEECH1;
        }
        //如果对面下载进度100%，则choke对方
        if (this.getSession().havePieces.cardinality() == this.getTask().getMetadataInfo().getPieceCount()) {
            log.debug("检测到下载完成节点:{} unchoked", getIpPort());
            return ChokeCondition.UNCHOKED;
        }
        //如果互相interested,切对方分享比低于0.1，则choke对方（分享率过低，吸血节点）
        if (this.getSession().mySessionInfo.getIsInterested()
                && this.getSession().peerSessionInfo.getIsInterested()
                && (this.getSession().getDownloaded().get() > 1024 * 1024 || this.getSession().getUploaded().get() > 1024 * 1024)
                && this.getPeerShareRatio() < 0.1) {
            log.debug("检测到吸血节点(分享率低于0.1):{} choked", getIpPort());
            return ChokeCondition.CHOKED_LEECH2;
        }

        return ChokeCondition.UNCHOKED;
    }


    /**
     * 发送初始化消息 fast扩展 bitfield unchoke interested
     */
    public void sendInitMessage() {
        //未连接直接返回
        if (!isConnecting()) {
            return;
        }
        // metadata 扩展握手
        if (!isMetadataHandShakeSent()) {
            this.sendMetadataHandshakeMessage();
        }

        //本地初始化未完成则直接返回
        if (!pieceManager.isVerified()) {
            return;
        }


        //支持快速扩展
        // 发送fast扩展消息 have none / have all
        if (!session.isSendFastMessage.get() && isSupportFastExtension()) {

            if (pieceManager.isHaveAll()) {
//                log.debug("发送至peer:{},fast扩展消息:have all", getIpPort());
//                write(PeerMessageEncode.createHaveAllMessage());
                write(new TorrentHaveAllMessage(this));
            }
            if (pieceManager.isHaveNone()) {
//                log.debug("发送至peer:{},fast扩展消息:have none", getIpPort());
//                write(PeerMessageEncode.createHaveNoneMessage());
                write(new TorrentHaveNoneMessage(this));
            }
            session.isSendFastMessage.set(true);
        }
        // 发送 bitfield消息
        if (!session.isSendBitFieldMessage.get()) {
            write(new TorrentBitfieldMessage(this));
            session.isSendBitFieldMessage.set(true);
        }
        this.session.initHavePieces();

        if (isMetadataHandShakeDone() && this.session.havePieces != null) {
            this.checkChokeInterestStatus();
        }


        flush();

    }

    public void sendRejectMessage(int pieceIndex, int blockOffset, int blockLength) {
        writeAndFlush(new TorrentRejectMessage(this, pieceIndex, blockOffset, blockLength));
    }
    /**
     * 检测choke 状态P
     */
    public void checkChokeInterestStatus() {
        if (!getPieceManager().isVerified()) {
            return;
        }
        BitSet localHavePiece = pieceManager.getHaveAndIgnorePiece();
        BitSet peerHavePiece = session.havePieces;
        if (localHavePiece == null) {
            return;
        }
        if (peerHavePiece == null) {
            return;
        }
        ChokeCondition chokeCondition = this.chokeCondition();
        this.session.mySessionInfo.setChokeCondition(chokeCondition);
        if (this.session.mySessionInfo.getIsChoked()
                && pieceManager.getDownloadedPieces().get() > 0
                && chokeCondition == ChokeCondition.UNCHOKED
        ) {
            write(new TorrentUnchokeMessage(this));
            this.session.mySessionInfo.setIsChoked(false);
            this.emitEvent(new TorrentPeerStatusEvent(this, getTask()));
        }
        if (!this.session.mySessionInfo.getIsChoked()
                && chokeCondition != ChokeCondition.UNCHOKED) {
            write(new TorrentChokeMessage(this));
            this.session.mySessionInfo.setIsChoked(true);
            this.emitEvent(new TorrentPeerStatusEvent(this, getTask()));
        }

        // 对方有没有的数据则发送 interested
        if (!this.session.mySessionInfo.getIsInterested()
                && this.isInterested(localHavePiece, peerHavePiece)) {
            write(new TorrentInterestedMessage(this));
            this.session.mySessionInfo.setIsInterested(true);
            this.emitEvent(new TorrentPeerStatusEvent(this, getTask()));
        }
        if (this.session.mySessionInfo.getIsInterested()
                && !this.isInterested(localHavePiece, peerHavePiece)) {
            write(new TorrentNotInterestedMessage(this));
            this.session.mySessionInfo.setIsInterested(false);
            this.emitEvent(new TorrentPeerStatusEvent(this, getTask()));
        }
    }

    /**
     * 判断是否感兴趣
     */
    private boolean isInterested(BitSet localHavePiece, BitSet peerHavePiece) {
        // 1. 前置校验：空值/异常场景直接返回 false
        PieceManager pieceManager = this.getPieceManager();

        // 2. 快速判断：本地已是种子（所有 Piece 都有）→ 不感兴趣
        int totalPieceCount = pieceManager.getMetadataInfo().getPieceCount();
        if (localHavePiece.cardinality() == totalPieceCount) {
            return false;
        }

        // 3. 快速判断：Peer 无任何 Piece → 不感兴趣
        if (peerHavePiece.isEmpty()) {
            return false;
        }

        // 4. 核心逻辑：计算「本地缺失的 Piece」∩「Peer 拥有的 Piece」是否非空
        // 方式：复制本地已拥有的 Piece → 取反（得到缺失的 Piece）→ 与 Peer 的 Piece 做交集
        BitSet localMissingPiece = (BitSet) localHavePiece.clone();
        // 取反：0→1（缺失），1→0（已拥有），范围限定在 [0, totalPieceCount)
        localMissingPiece.flip(0, totalPieceCount);

        // 与 Peer 的 Piece 做交集（保留双方都为 1 的位）
        localMissingPiece.and(peerHavePiece);

        // 5. 最终判断：交集非空 → 感兴趣；否则不感兴趣
        boolean hasInterest = !localMissingPiece.isEmpty();

//        // 6. 可选优化：排除「Peer 已被 Choke 且短期内不会 Unchoke」的场景（减少无效 Interested）
//        if (hasInterest) {
//            hasInterest = isPeerUnchokeAble();
//        }

        return hasInterest;
    }


    /**
     * 当 peer 断开连接时
     */
    public synchronized void onDisconnect() {
        if (this.session == null) {
            return;
        }
        //发送断开连接消息（tcp处理器会忽略并且直接断开，utp会发送ST_FIN消息
        writeAndFlush(new PeerDisconnectMessage(this));

        log.debug("peer:{}断开连接", getIpPort());

        pieceManager.onPeerDisconnect(this);
        this.session.setClosed(true);
        this.session = null;
        this.emitEvent(new TorrentPeerDisconnectedEvent(this, getTask()));
    }

    public boolean haveAll() {
        if (session == null) {
            return false;
        }
        if (session.fastExtendedInfo == null) {
            return false;
        }
        return this.session.fastExtendedInfo.getHaveAll();
    }

    public boolean havePiece(int index) {
        if (this.session == null) {
            return false;
        }
        if (this.session.fastExtendedInfo.getHaveAll()) {
            return true;
        }

        if (session.havePieces != null) {
            return session.havePieces.get(index);
        }
        return false;

    }


    protected void emitEvent(TorrentEvent event) {
        this.getPieceManager().getTask().emitEvent(event);
    }


    //TODO    /**
//     * ：判断 Peer 是否有机会 Unchoke 本端（避免对永久 Choke 的 Peer 发送 Interested）
//     * @return true=Peer 可能 Unchoke 本端，false=Peer 已 Choke 且无交互价值
//     */
//    private boolean isPeerUnchokeAble() {
//        // 场景1：Peer 已对本端 Unchoke → 有效
//        if (!this.isChokedByPeer()) {
//            return true;
//        }
//        // 场景2：Peer 是乐观 Unchoke 候选（30 秒内可能被乐观 Unchoke）→ 有效
//        if (this.isOptimisticUnchokeCandidate()) {
//            return true;
//        }
//        // 场景3：Peer 近期有互惠行为（本端向其上传过数据）→ 有效
//        if (this.getUploadedToPeer() > 1024 * 10) { // 上传超过 10KB
//            return true;
//        }
//        // 其他场景：Peer 已 Choke 且无交互价值 → 不感兴趣
//        return false;
//    }


    /**
     *
     * 请求更多的分片
     */
    public void requestMorePiece() {

        if (!isRequestingPiece.compareAndSet(false, true)) {
            return;
        }

        try {
            if (!isConnecting() || getTask().isPaused() || getTask().isStopped()) {
                return;
            }
//            if (getRequestingPieceCount() > 1) {
//                return;
//            }
            //获取请求 piece的消息
            List<TorrentRequestMessage> requestPieceMessages = this.getPieceManager().getRequestPieceMessages(this);
            requestPieceMessages.forEach(this::write);
        } finally {
            isRequestingPiece.set(false);
        }
    }

    /**
     * 是否支持 metadata扩展 <br>
     * <a href="https://www.bittorrent.org/beps/bep_0010.html">参考资料</a>
     *
     */
    public boolean isSupportMetadataExtension() {
        if (this.session.peerExtendedSupportInfo == null) {
            return false;
        }
        return this.session.peerExtendedSupportInfo.getSupportMetadataExtension();
    }

    @Override
    public int hashCode() {
        return Objects.hash(Arrays.hashCode(ipBytes), Arrays.hashCode(portBytes));
    }

    /**
     * peer 初始化会话状态
     */
    public void initSession(Channel channel, PendingPeer pendingPeer) {
        this.failedCount.set(0);
        this.session = new PeerSession(this, channel, pendingPeer != null ? pendingPeer.getPeerMessageEncryption() : null, pendingPeer != null ? pendingPeer.getRole() : ConnectionRole.SERVER);
    }


    public MetadataExtendInfo getMetadataExtendInfo() {
        if (session == null) {
            return null;
        }
        return session.metadataExtendInfo;
    }

    public PeerSessionInfo getPeerSessionInfo() {
        if (session == null) {
            return null;
        }
        return session.getPeerSessionInfo();
    }

    public PeerSessionInfo getMyPeerSessionInfo() {
        if (session == null) {
            return null;
        }
        return session.getMySessionInfo();
    }


    public FastExtendedInfo getFastExtendedInfo() {
        if (session == null) {
            return null;
        }
        return session.fastExtendedInfo;
    }


    public void setPeerExtendedSupportInfo(byte[] extensionsBytes) {
        session.peerExtendedSupportInfo = new PeerExtendedSupportInfo(extensionsBytes);
    }


    public void writeAndFlush(TorrentMessage torrentMessage) {
        if (session == null) {
            log.debug("session is null");
            return;
        }
        if (session.getChannel() == null) {
            log.debug("channel is null");
            return;
        }
        if (!session.getChannel().isActive()) {
            log.debug("channel is not active");
            return;
        }
        if (getTask().getTaskManager().isEnableSavePeerInteractionLog()) {
            this.addInteractionLog(new InteractionLogItem(torrentMessage));
        }
        session.getChannel().writeAndFlush(new PeerMessage(this, torrentMessage, session.getChannel()));
    }

    public void addInteractionLog(InteractionLogItem interactionLogItem) {
        synchronized (interactionLog) {
            if (interactionLog.size() >= 1000) {
                interactionLog.poll(); // 用 poll() 而不是 take()，避免阻塞
            }
            interactionLog.offer(interactionLogItem); // 用 offer() 更安全
        }
    }

    public boolean isConnecting() {
        if (session == null) {
            return false;
        }
        if (session.getChannel() == null) {
            return false;
        }
        return session.getChannel().isActive();
    }

    /**
     * 是否种子节点（连接进度100%
     */
    public boolean isSeed() {
        if (session == null) {
            return false;
        }
        if (getSession().havePieces == null) {
            return false;
        }
        return haveAll() || getSession().havePieces.cardinality() >= getPieceManager().getMetadataInfo().getPieceCount();
    }

    public void flush() {
        if (session == null) {
            return;
        }
        if (session.getChannel() == null) {
            return;
        }
        if (!session.getChannel().isActive()) {
            log.error("channel:{} is not active", getIpPort());
            return;
        }
        session.getChannel().flush();
    }

    public void write(TorrentMessage torrentMessage) {
        if (session == null) {
            log.error("session is null");
            return;
        }
        if (session.getChannel() == null) {
            log.error("channel is null");
            return;
        }
        if (!session.getChannel().isActive()) {
            log.error("channel is not active");
            return;
        }
        if (getTask().getTaskManager().isEnableSavePeerInteractionLog()) {
            this.addInteractionLog(new InteractionLogItem(torrentMessage));
        }
        session.getChannel().write(new PeerMessage(this, torrentMessage, session.getChannel()));
    }

    /**
     * 关闭该peer的连接
     */
    public synchronized void closeConnection() {
        if (this.session == null) {
            return;
        }
        this.onDisconnect();
    }


    public void onMessage(TorrentReceiveMessage torrentReceiveMessage) {
        try {
            if (getTask().getTaskManager().printPeerMessageLog()) {
                log.debug("收到peer:{} 消息:{}", torrentReceiveMessage.getPeer().getIpPort(), torrentReceiveMessage.getChineseDesc());
            }
            PeerMessageTypeEnum messageTypeEnum = torrentReceiveMessage.getType();
            peerHandler.updateActiveTime();
            if (getTask().getTaskManager().isEnableSavePeerInteractionLog()) {
                this.addInteractionLog(new InteractionLogItem(torrentReceiveMessage));
            }
            switch (messageTypeEnum) {
                case KEEP_ALIVE -> {
                }
                case CHOKE -> peerHandler.onChokeMessage();
                case UNCHOKE -> peerHandler.onUnchokeMessage();
                case INTERESTED -> peerHandler.onInterestedMessage();
                case NOT_INTERESTED -> peerHandler.onNotInterestedMessage();
                case HAVE -> peerHandler.onHave(((TorrentReceiveHaveMessage) torrentReceiveMessage).getPieceIndex());
                case BITFIELD ->
                        peerHandler.onBitfield(((TorrentReceiveBitfieldMessage) torrentReceiveMessage).getBitfieldData());
                case REQUEST ->
                        peerHandler.onRequest(((TorrentReceiveRequestMessage) torrentReceiveMessage).getPieceIndex(), ((TorrentReceiveRequestMessage) torrentReceiveMessage).getBlockOffset(), ((TorrentReceiveRequestMessage) torrentReceiveMessage).getBlockLength());
                case PIECE ->
                        peerHandler.onPiece(((TorrentReceivePieceMessage) torrentReceiveMessage).getPieceIndex(), ((TorrentReceivePieceMessage) torrentReceiveMessage).getBlockOffset(), ((TorrentReceivePieceMessage) torrentReceiveMessage).getBlockData());
                case CANCEL ->
                        peerHandler.onCancel(((TorrentReceiveCancelMessage) torrentReceiveMessage).getPieceIndex(), ((TorrentReceiveCancelMessage) torrentReceiveMessage).getBlockOffset());
                //Peers supporting the DHT set the last bit of the 8-byte reserved flags exchanged in the BitTorrent protocol handshake. Peer receiving a handshake indicating the remote peer supports the DHT should send a PORT message. It begins with byte 0x09 and has a two byte payload containing the UDP port of the DHT node in network byte order. Peers that receive this message should attempt to ping the node on the received port and IP address of the remote peer. If a response to the ping is recieved, the node should attempt to insert the new contact information into their routing table according to the usual rules.
                //https://www.bittorrent.org/beps/bep_0005.html#bittorrent-protocol-extension
                case PORT -> peerHandler.onDhtPort(((TorrentReceivePortMessage) torrentReceiveMessage).getPort());
                //https://www.bittorrent.org/beps/bep_0004.html
                case SUGGEST ->
                        peerHandler.onSuggest(((TorrentReceiveSuggestMessage) torrentReceiveMessage).getPieceIndex());
                //https://www.bittorrent.org/beps/bep_0006.html
                case HAVE_ALL -> peerHandler.onHaveAllMessage();
                //https://www.bittorrent.org/beps/bep_0006.html
                case HAVE_NONE -> peerHandler.onHaveNoneMessage();
                //https://www.bittorrent.org/beps/bep_0004.html
                case REJECT ->
                        peerHandler.onReject(((TorrentReceiveRejectMessage) torrentReceiveMessage).getPieceIndex(), ((TorrentReceiveRejectMessage) torrentReceiveMessage).getBlockOffset(), ((TorrentReceiveRejectMessage) torrentReceiveMessage).getBlockLength());
                //https://www.bittorrent.org/beps/bep_0006.html
                //https://www.bittorrent.org/beps/bep_0004.html
                case ALLOWED_FAST ->
                        peerHandler.onAllowFast(((TorrentReceiveAllowFastMessage) torrentReceiveMessage).getPieceIndex());
//            //参考资料https://www.bittorrent.org/beps/bep_0010.html
                case METADATA_EXTENSION -> {
                    if (torrentReceiveMessage instanceof TorrentReceiveMetadataHandshakeMessage torrentReceiveMetadataHandshakeMessage) {
                        // 保存metadata握手信息
                        peerHandler.onMetadataHandShakeMessage(torrentReceiveMetadataHandshakeMessage.getHandshakeData());
                    } else if (torrentReceiveMessage instanceof TorrentReceiveMetadataRequestPieceMessage torrentReceiveMetadataRequestPieceMessage) {
                        peerHandler.onMetadataPieceRequestMessage(torrentReceiveMetadataRequestPieceMessage.getPieceIndex());
                    } else if (torrentReceiveMessage instanceof TorrentReceiveMetadataPieceDataMessage torrentReceiveMetadataPieceDataMessage) {
                        peerHandler.onMetadataPieceDataMessage(torrentReceiveMetadataPieceDataMessage.getInfoMap(), torrentReceiveMetadataPieceDataMessage.getPieceIndex());
                    } else if (torrentReceiveMessage instanceof TorrentReceiveMetadataRejectMessage torrentReceiveMetadataRejectMessage) {
                        peerHandler.onMetadataRejectMessage(torrentReceiveMetadataRejectMessage.getPieceIndex());
                    } else if (torrentReceiveMessage instanceof TorrentReceiveMetadataUtPexMessage torrentReceiveMetadataUtPexMessage) {
                        peerHandler.onMetadataUtPexMessage(torrentReceiveMetadataUtPexMessage.getUtPexData());
                    } else {
                        log.error("未知metadata消息类型: {}", torrentReceiveMessage);
                    }
                }
                default -> log.error("未知消息类型: {}", torrentReceiveMessage.getType());
            }
        } catch (Exception e) {
            log.error("处理消息异常:", e);
            throw e;
        }

    }

    private void sendChokeMessage() {
//        ByteBuf chokeMessage = PeerMessageEncode.createChokeMessage();
        writeAndFlush(new TorrentChokeMessage(this));
//        log.debug("发送choked消息到: {}", this.getIpPort(), this.getPort());
    }


    public void onHandshakeDone(PeerHandshakeMessageDecode peerHandshakeMessageDecode) {

        // 读取协议长度
        if (peerHandshakeMessageDecode.getProtocolLength() != 19) {
            if (getTask().getTaskManager().printPeerMessageLog()) {

                log.debug("无效的协议长度: {},,关闭连接", peerHandshakeMessageDecode.getProtocolLength());
            }
            closeConnection();
            return;
        }

        // 读取协议字符串
        String protocol = new String(peerHandshakeMessageDecode.getProtocolBytes(), StandardCharsets.US_ASCII);
        if (!"BitTorrent protocol".equals(protocol)) {
            if (getTask().getTaskManager().printPeerMessageLog()) {
                log.debug("不支持的协议: {},,关闭连接", protocol);
            }
            closeConnection();
            return;
        }


        // 读取保留字
        if (getTask().getTaskManager().printPeerMessageLog()) {
            log.debug("对端的保留字节: {}", ByteUtils.bytes2HexString(peerHandshakeMessageDecode.getExtensionBytes()));
        }
        // 读取对方的info hash (20字节)
        if (!Arrays.equals(fileNodeId, peerHandshakeMessageDecode.getInfoHashBytes())) {
            log.error("文件节点ID不匹配");
            closeConnection();
            return;
        }
        // 读取对方的peer id (20字节)
        Task task = getTask().getTaskManager().getTask(ByteUtils.bytes2HexString(peerHandshakeMessageDecode.getInfoHashBytes()));
        if (task == null) {
            log.error("未知的文件");
            closeConnection();
            return;
        }
        if (!task.canConnect()) {

            log.error("当前不允许连接");
            closeConnection();
            return;
        }
        //握手成功事件
        this.emitEvent(new PeerHandshakeSuccessEvent(this, this.getTask()));
        //保存对方的peerId
        this.setPeerId(peerHandshakeMessageDecode.getPeerIdBytes());
        this.setPeerExtendedSupportInfo(peerHandshakeMessageDecode.getExtensionBytes());

        this.sendInitMessage();

    }


    public void pause() {
        sendInitMessage();
    }


    public void resume() {
        sendInitMessage();
    }

    public PeerMessageEncryption getPeerMessageEncryption() {
        if (session == null) {
            return null;
        }
        return session.getPeerMessageEncryption();
    }

    public byte[] decrypt(byte[] lengthBytes) {
        if (getPeerMessageEncryption() == null) {
            return lengthBytes;
        } else {
            return getPeerMessageEncryption().decrypt(lengthBytes);
        }
    }

    public int getRequestingLength() {
        return session.pieceBlockRequestTimestampMap.size();
    }


    /**
     * 是否存在快速
     */
    public boolean haveFastAllow() {
        if (session == null) {
            return false;
        }
        if (session.getAllowFastPieces() == null) {
            return false;
        }
        return session.getAllowFastPieces().cardinality() > 0;
    }

    /**
     * 是否能从该peer下载 该分片
     */
    public boolean canRequestPiece(int pieceIndex) {
        if (session == null) {
            return false;
        }
        //阻塞时关注fast allow
        if (getPeerSessionInfo().getIsChoked()) {
            if (session.getAllowFastPieces() == null) {
                return false;
            }
            return session.getAllowFastPieces().get(pieceIndex);
        }
        //未阻塞
        else {
            return havePiece(pieceIndex);
        }


    }

    public boolean isUploadHavePiece(int pieceIndex) {

        if (session == null) {
            return false;
        }
        return session.isUploadPieceHave(pieceIndex);
    }

    public void clearIsUploadHavePiece() {
        if (session == null) {
            return;
        }
        session.clearIsUploadHavePiece();
    }


    public void incrementFailedCount() {
        int i = this.failedCount.getAndIncrement();
        this.nextAllowTime = (long) (System.currentTimeMillis() + 60 * 1000 * Math.pow(2, i));
    }

    public boolean canConnect() {
        return System.currentTimeMillis() >= nextAllowTime;
    }

    public double getProgress() {
        if (session == null) {
            return 0.0d;
        }
        return getSession().getProgress();
    }

    public ConnectionRole getRole() {
        if (session == null) {
            return null;
        }
        return session.getConnectionRole();
    }

    public ConnectionMode getConnectionMode() {
        if (session == null) {
            return null;
        }
        return session.getConnectionMode();
    }


    public PendingPieceRequest takePendingRequest() {
        if (session == null) {
            return null;
        }
        return session.takePendingRequest();
    }

    public int getPendingRequestCount() {
        if (session == null) {
            return 0;
        }
        return session.getPendingRequestCount();
    }

    public void addDownloaded(int length) {
        this.downloaded.addAndGet(length);
        if (session != null) {
            session.getDownloaded().addAndGet(length);
        }
    }

    public void addUploaded(int length) {
        this.uploaded.addAndGet(length);
        if (session != null) {
            session.getUploaded().addAndGet(length);
        }
    }


}
