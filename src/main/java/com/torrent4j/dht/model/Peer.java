package com.torrent4j.dht.model;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.handler.PeerHandler;
import com.torrent4j.manager.MetadataPieceManager;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.manager.Task;
import com.torrent4j.manager.taskevent.*;
import com.torrent4j.model.*;
import com.torrent4j.model.message.receive.*;
import com.torrent4j.model.message.send.*;
import com.torrent4j.server.message.PeerMessage;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import com.torrent4j.utils.TorrentUtils;
import io.netty.channel.Channel;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
public class Peer {
    /**
     * 传输的torrent的infoHash
     * TODO 所有peer共用同一个bytes,节省内存
     */
    @Getter
    private final byte[] fileNodeId;

    private final byte[] ipBytes;

    private final byte[] portBytes;

    /**
     * 已下载的字节数 对面下载的，也就是我这边上传给他的
     */
    @Getter
    private final AtomicLong downloaded = new AtomicLong(0);
    /**
     * 上传的字节数  对面上传的，也就是我这边下载的
     */
    @Getter
    private final AtomicLong uploaded = new AtomicLong(0);

    /**
     * 当前该 peer 的连接模式
     */
    @Getter
    @Setter
    private ConnectionMode connectionMode;


    /**
     * TOOD get_peers 会返回一个token 做种时需要
     */
    private String token;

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
     * 上一次交互的时间
     */
    @Getter
    private long lifeTime;

    /**
     * 会话状态（每次重新连接会初始化该状态
     */

    private PeerSession session;


    /**
     * 缓存请求数据
     */
    private final List<TorrentRequestMessage> cachedRequestDataList = new ArrayList<>();

    private final AtomicBoolean isPause = new AtomicBoolean(false);

    @Getter
    private final long connectionTime = System.currentTimeMillis();


    private Peer(byte[] fileNodeId, byte[] ipBytes, byte[] portBytes) {
        this.fileNodeId = fileNodeId;
        this.ipBytes = ipBytes;
        this.portBytes = portBytes;
        this.peerHandler = new PeerHandler(this);
    }

    private Peer(byte[] fileNodeId, String ip, int port) {
        this(fileNodeId, NetUtils.parseIpToBytes(ip), NetUtils.parsePortToBytes(port));
    }

    public static Peer from(PendingPeer pendingPeer) {
        return new Peer(pendingPeer.getFileNodeId(), pendingPeer.getIp(), pendingPeer.getPort());

    }

    public static Peer from(byte[] infoHashBytes, String ip, int port) {
        return new Peer(infoHashBytes, ip, port);
    }


    public boolean isMetadataHandShakeDone() {
        return this.session.isMetadataHandShakeSent.get() && this.session.isMetadataHandShakeReceived.get();
    }

    public boolean isMetadataHandShakeSent() {
        return this.session.isMetadataHandShakeSent.get();
    }


//    public boolean isHandshakeDone() {
//        return this.session.isHandShakeSent.get() && this.session.isHandShakeReceived.get();
//    }

//    public boolean isHandshakeSent() {
//        return this.session.isHandShakeSent.get();
//    }
//
//    public boolean isHandshakeReceived() {
//        return this.session.isHandShakeReceived.get();
//    }

    public String getIp() {
        return NetUtils.convertIp(ipBytes);
    }

    public Integer getPort() {
        return NetUtils.convertPort(portBytes);
    }

    public String getIpPort() {
        return NetUtils.convertIpPort(getIp(), getPort());
    }


//    public void handShakeSent() {

    /// /        this.session.isHandShakeSent.set(true);
//        if (isHandshakeDone()) {
//            this.getTask().emitEvent(new PeerHandshakeSuccessEvent(this, getTask()));
//        }
//    }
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


    public void initHavePieces() {
        if (this.session.havePieces != null) {
            return;
        }
        if (this.pieceManager.getMetadataInfo() == null) {
            return;
        }
        int pieceCount = this.pieceManager.getMetadataInfo().getPieceCount();
        if (this.session.fastExtendedInfo.getHaveAll()) {

            this.session.havePieces = new BitSet(pieceCount);
            this.session.havePieces.set(1, pieceCount);
            for (int i = 0; i < this.getMetadataInfo().getPieceCount(); i++) {
                this.markPieceAvailable(i);
            }
        } else if (this.session.fastExtendedInfo.getHaveNone()) {
            this.session.havePieces = new BitSet(pieceCount);
        } else if (this.session.bitfield != null) {
            this.session.havePieces = TorrentUtils.getBitSet(this.session.bitfield, pieceCount);
        }
        if (this.session.havePieces != null) {
            log.debug("初始化peer 拥有的分片结束  总 Piece 数={}, 拥有 Piece 数={} ，拥有的piece列表:{}", pieceCount,
                    this.session.havePieces.cardinality(),
                    TorrentUtils.getHavePieceList(this.session.havePieces).stream().map(Object::toString).collect(Collectors.joining(","))

            );
        }
        this.session.bitfield = null;


    }

    /**
     * 请求pieceBlock
     */
    public void onRequestPieceBlock(int pieceIndex, int blockIndex) {
//        log.debug("{}:{} 设置正在下载分片,{}:{}", getIp(), getPort(), pieceIndex, blockIndex);
        session.pieceBlockRequestTimestampMap.put(pieceIndex + ":" + blockIndex, System.currentTimeMillis());
        this.emitEvent(new BlockRequestedEvent(this, getTask(), pieceIndex, blockIndex));
    }


    /**
     * 请求 pieceBlock完成
     */
    public void onReceivedPieceBlock(int pieceIndex, int blockIndex, int blockLength) {
        this.setNotRequestPieceBlock(pieceIndex, blockIndex, "received");
        this.emitEvent(new BlockReceivedEvent(this, getTask(), pieceIndex, blockIndex));
        this.getTask().emitDownloadData(blockLength);
    }

    private void setNotRequestPieceBlock(int pieceIndex, int blockIndex, String reason) {
//        log.info("{}:{} 设置没有正在下载分片,{}:{},reason:{}", getIp(), getPort(), pieceIndex, blockIndex, reason);
        session.pieceBlockRequestTimestampMap.remove(pieceIndex + ":" + blockIndex);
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
                log.info("{}:{} 设置没有正在下载分片,{}:{},reason:{}", getIp(), getPort(), pieceIndex, blockIndex, "timeout");

                pieceManager.onPeerBlockRemove(this, pieceIndex, blockIndex);
                iterator.remove();
            }
        }


    }

    /**
     * 获取该peer剩余能获取的数量
     * //TODO 考虑动态扩容 本地环境 utp协议16个并发，单per大约295KB/s
     */
    public int getRestPieceBlockRequestCount() {
        int size = getTask().getTaskManager().getTaskManagerConfig().getPeerBaseConcurrentBlockRequests() - session.pieceBlockRequestTimestampMap.size();
        return Math.max(size, 0);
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
        return String.format("%s:%s,infoHash:%s", getIp(), getPort(), ByteUtils.bytes2HexString(fileNodeId));
    }

    /**
     * 发送metadata扩展握手消息
     */
    private void sendMetadataHandshakeMessage() {
        if (isMetadataHandShakeSent()) {
            return;
        }
        //发送metadata扩展信息
        if (!isSupportMetadataExtension()) {
            return;
        }
        // 发送metadata扩展信息
//        write(PeerMessageEncode.createMetadataHandshakeMessage(this));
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
     * 发送初始化消息 fast扩展 bitfield unchoke interested
     */
    public void sendInitMessage() {

        this.sendMetadataHandshakeMessage();

        PieceManager pieceManager = this.getPieceManager();
        if (!pieceManager.getVerified().get()) {
            return;
        }
        // 发送 bitfield消息
        this.initHavePieces();

        //支持快速扩展
        // 发送fast扩展消息 have none / have all
        if (!session.isSendFastMessage.get() && isSupportFastExtension()) {

            if (pieceManager.isHaveAll()) {
                log.info("发送至peer:{},fast扩展消息:have all", getIp());
//                write(PeerMessageEncode.createHaveAllMessage());
                write(new TorrentHaveAllMessage(this));
            }
            if (pieceManager.isHaveNone()) {
                log.info("发送至peer:{},fast扩展消息:have none", getIp());
//                write(PeerMessageEncode.createHaveNoneMessage());
                write(new TorrentHaveNoneMessage(this));
            }
            session.isSendFastMessage.set(true);
        }
        if (!session.isSendBitFieldMessage.get() /*&& isHandshakeDone()*/) {
//            ByteBuf bitfieldMessage = PeerMessageEncode.createBitfieldMessage(pieceManager);
//            log.debug("发送至peer:{},bitfield 消息", getIp());
//            write(bitfieldMessage);
            write(new TorrentBitfieldMessage(this));
            session.isSendBitFieldMessage.set(true);
        }

        // 自身有数据则unchoke
        if (this.session.mySessionInfo.getIsChoked() && pieceManager.getDownloadedPieces().get() > 0 && !isPause.get()) {
//            log.debug("发送 peer:{} unchoke message", getIp());
//            write(PeerMessageEncode.createUnchokeMessage());
            write(new TorrentUnchokeMessage(this));
            this.session.mySessionInfo.setIsChoked(false);
        }
        // 对方有没有的数据则发送interested
        if (!this.session.mySessionInfo.getIsInterested() && isInterested()) {
            log.info("发送 peer :{} interested message", getIp());
//            write(PeerMessageEncode.createInterestedMessage());
            write(new TorrentInterestedMessage(this));
            this.session.mySessionInfo.setIsInterested(true);
        }


//        if (isWrite) {
        flush();
//        }

    }

    /**
     * 判断是否感兴趣 TODO 待确认
     */
    private boolean isInterested() {
        // 1. 前置校验：空值/异常场景直接返回 false
        PieceManager pieceManager = this.getPieceManager();
        BitSet localHavePiece = pieceManager.getHavePieces();
        BitSet peerHavePiece = session.havePieces;
        if (localHavePiece == null || peerHavePiece == null) {
            return false;
        }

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
     * 标记该节点那个个piece已经完成（可以下载）
     * haveAll 和bitField 应该只累计一次
     *
     * @param pieceIndex pieceIndex
     */
    public void markPieceAvailable(int pieceIndex) {
        log.info("peer:{},标记分片 {} 为可用", getIp(), pieceIndex);

        if (session.havePieces != null && !this.session.fastExtendedInfo.getHaveAll()) {
            session.havePieces.set(pieceIndex);
            this.pieceManager.onPieceExist(pieceIndex);
        }
    }


    /**
     * 当 peer 断开连接时
     */
    public void onDisconnect() {
        try {
            getTask().getTaskManager().getUdpServer().getUtpConnectionManager().removeUtpConnection(this.getIp(), this.getPort());
        } catch (Exception e) {
            log.error("remove Utp Connection error ", e);
        }
        log.info("peer:{}断开连接", getIp());

        pieceManager.onPeerDisconnect(this);
        this.emitEvent(new PeerDisconnectedEvent(this, getTask()));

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


    private void emitEvent(TorrentEventData event) {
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
     * 请求更多的piece
     *
     * @return 是否push（flush
     */
    public synchronized boolean requestMorePiece() {
        if (!isConnecting() || isPause.get()) {
            return false;
        }

        //获取请求piece的消息
        List<TorrentRequestMessage> requestPieceMessages = this.getPieceManager().getRequestPieceMessages(this);
        this.cachedRequestDataList.addAll(requestPieceMessages);


        if (this.cachedRequestDataList.size() > 8
                //或者获取不到请求了
                || (requestPieceMessages.isEmpty() && !this.cachedRequestDataList.isEmpty())
                //如果是估计是最后一次，也直接发送
                || (!this.cachedRequestDataList.isEmpty() && this.getPieceManager().getMetadataInfo().getPieceCount() - getPieceManager().getDownloadedPieces().get() <= 1)) {

            this.cachedRequestDataList.forEach(this::write);
            this.cachedRequestDataList.clear();
            flush();
            return true;
        }
        return false;
    }

    public void addRequestData(List<TorrentRequestMessage> requestPieceMessages) {
        cachedRequestDataList.addAll(requestPieceMessages);

    }

    /**
     * 是否支持metadata扩展 <br>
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


        this.session = new PeerSession(this, channel, pendingPeer != null ? pendingPeer.getPeerMessageEncryption() : null);
    }


    public MetadataExtendInfo getMetadataExtendInfo() {
        return session.metadataExtendInfo;
    }

    public PeerSessionInfo getPeerSessionInfo() {
        return session.getPeerSessionInfo();
    }

    public FastExtendedInfo getFastExtendedInfo() {
        return session.fastExtendedInfo;
    }

    public void setBitfield(byte[] bitfield) {
        session.bitfield = bitfield;
    }

    public void setPeerExtendedSupportInfo(byte[] extensionsBytes) {
        session.peerExtendedSupportInfo = new PeerExtendedSupportInfo(extensionsBytes);
    }

    public void setPeerId(byte[] theirPeerId) {
        session.setPeerId(theirPeerId);
    }

    public void writeAndFlush(TorrentMessage torrentMessage) {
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
        session.getChannel().writeAndFlush(new PeerMessage(this, torrentMessage, session.getChannel()));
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

    public void flush() {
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
        session.getChannel().flush();
    }

    public void write(TorrentMessage byteBuf) {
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
        session.getChannel().write(new PeerMessage(this, byteBuf, session.getChannel()));
    }

    /**
     * 关闭该peer的连接
     */
    public void closeConnection() {
        //发送断开连接消息（tcp处理器会忽略并且直接断开，utp会发送ST_FIN消息
        writeAndFlush(new PeerDisconnectMessage(this));
        this.onDisconnect();
        this.session = null;
    }


    public void onMessage(TorrentReceiveMessage torrentReceiveMessage) {
        try {
            PeerMessageTypeEnum messageTypeEnum = torrentReceiveMessage.getType();
            switch (messageTypeEnum) {
                case CHOKE -> peerHandler.onChokeMessage();
                case UNCHOKE -> peerHandler.onUnchokeMessage();
                case INTERESTED -> peerHandler.onInterestedMessage();
                case NOT_INTERESTED -> peerHandler.onNotInterestedMessage();
                case HAVE -> peerHandler.onHave(((TorrentReceiveHaveMessage) torrentReceiveMessage).getPieceIndex());
                case BITFIELD -> peerHandler.onBitfield(((TorrentReceiveBitfieldMessage) torrentReceiveMessage).getBitfieldData());
                case REQUEST -> peerHandler.onRequest(((TorrentReceiveRequestMessage) torrentReceiveMessage).getPieceIndex(),
                        ((TorrentReceiveRequestMessage) torrentReceiveMessage).getBlockOffset(),
                        ((TorrentReceiveRequestMessage) torrentReceiveMessage).getBlockLength());
                case PIECE -> peerHandler.onPiece(((TorrentReceivePieceMessage) torrentReceiveMessage).getPieceIndex(),
                        ((TorrentReceivePieceMessage) torrentReceiveMessage).getBlockOffset(),
                        ((TorrentReceivePieceMessage) torrentReceiveMessage).getBlockData());
                case CANCEL -> peerHandler.onCancel(((TorrentReceiveCancelMessage) torrentReceiveMessage).getPieceIndex());
                //Peers supporting the DHT set the last bit of the 8-byte reserved flags exchanged in the BitTorrent protocol handshake. Peer receiving a handshake indicating the remote peer supports the DHT should send a PORT message. It begins with byte 0x09 and has a two byte payload containing the UDP port of the DHT node in network byte order. Peers that receive this message should attempt to ping the node on the received port and IP address of the remote peer. If a response to the ping is recieved, the node should attempt to insert the new contact information into their routing table according to the usual rules.
                //https://www.bittorrent.org/beps/bep_0005.html#bittorrent-protocol-extension
                case PORT -> peerHandler.onDhtPort(((TorrentReceivePortMessage) torrentReceiveMessage).getPort());
                //https://www.bittorrent.org/beps/bep_0004.html
                case SUGGEST -> peerHandler.onSuggest(((TorrentReceiveSuggestMessage) torrentReceiveMessage).getPieceIndex());
                //https://www.bittorrent.org/beps/bep_0006.html
                case HAVE_ALL -> peerHandler.onHaveAllMessage();
                //https://www.bittorrent.org/beps/bep_0006.html
                case HAVE_NONE -> peerHandler.onHaveNoneMessage();
                //https://www.bittorrent.org/beps/bep_0004.html
                case REJECT -> peerHandler.onReject(((TorrentReceiveRejectMessage) torrentReceiveMessage).getPieceIndex(),
                        ((TorrentReceiveRejectMessage) torrentReceiveMessage).getBlockOffset(),
                        ((TorrentReceiveRejectMessage) torrentReceiveMessage).getBlockLength());
                //https://www.bittorrent.org/beps/bep_0006.html
                //https://www.bittorrent.org/beps/bep_0004.html
                case ALLOWED_FAST -> peerHandler.onAllowFast(((TorrentReceiveAllowFastMessage) torrentReceiveMessage).getPieceIndex());
//            //参考资料https://www.bittorrent.org/beps/bep_0010.html
                case METADATA_EXTENSION -> {
                    if (torrentReceiveMessage instanceof TorrentReceiveMetadataHandshakeMessage torrentReceiveMetadataHandshakeMessage) {
                        // 保存metadata握手信息
                        peerHandler.handleMetadataHandShakeMessage(torrentReceiveMetadataHandshakeMessage.getHandshakeData());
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
        log.info("发送choked消息到: {}:{}", this.getIp(), this.getPort());
    }


    public void onHandshakeDone(PeerHandshakeMessageDecode decode) {

        // 读取协议长度
        if (decode.getProtocolLength() != 19) {
            log.info("无效的协议长度: {},,关闭连接", decode.getProtocolLength());
            closeConnection();
            return;
        }

        // 读取协议字符串
        String protocol = new String(decode.getProtocolBytes(), StandardCharsets.US_ASCII);
        if (!"BitTorrent protocol".equals(protocol)) {
            log.info("不支持的协议: {},,关闭连接", protocol);
            closeConnection();
            return;
        }

        // 读取保留字
        log.info("对端的保留字节: {}", ByteUtils.bytes2HexString(decode.getExtensionBytes()));


        // 读取对方的info hash (20字节)
        if (!Arrays.equals(fileNodeId, decode.getInfoHashBytes())) {
            log.error("文件节点ID不匹配");
            closeConnection();
            return;
        }
        // 读取对方的peer id (20字节)
        Task task = getTask().getTaskManager().getTask(ByteUtils.bytes2HexString(decode.getInfoHashBytes()));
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
        //保存对方的peerId
        this.setPeerId(decode.getPeerIdBytes());
        this.setPeerExtendedSupportInfo(decode.getExtensionBytes());
//        log.debug("握手成功! 协议: {}", protocol);
//        if (!this.isHandshakeSent()) {
//            this.sendHandshakeMessage();
//        }
//        this.session.isHandShakeReceived.set(true);
//        if (isHandshakeDone()) {
//            this.getTask().emitEvent(new PeerHandshakeSuccessEvent(this, getTask()));

        this.sendInitMessage();
//        }
    }


    /**
     * 收到心跳包
     */
    public void onHeartBeat() {
        this.lifeTime = System.currentTimeMillis();
    }

    public void pause() {
        this.isPause.set(true);
        //发送choked 消息
        sendChokeMessage();

    }


    public void resume() {
        this.isPause.set(false);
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
     * 判断是否能连这个 peer
     */
    public boolean canConnect() {


        if (this.isConnecting()) {
            return false;
        }
        //TODO 判断连接几次了。超时后需要延长连接间隔
        //TODO 判断是否需要尝试其他连接
        return true;
    }
}
