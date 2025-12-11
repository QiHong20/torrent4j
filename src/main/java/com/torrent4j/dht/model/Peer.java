package com.torrent4j.dht.model;

import com.torrent4j.manager.MetadataPieceManager;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.manager.Task;
import com.torrent4j.manager.event.*;
import com.torrent4j.model.*;
import com.torrent4j.utils.BitfieldUtils;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.PeerMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.BitSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
public class Peer {
    /**
     * 传输的torrent 的fileid
     */
    @Getter
    private final byte[] fileNodeId;
    /**
     * 连接的节点的id
     */
    @Setter
    @Getter
    private byte[] peerId;
    /**
     * 已下载的字节数 对面下载的，也就是我这边上传给他的
     */
    private long downloaded;
    /**
     * 上传的字节数  对面上传的，也就是我这边下载的
     */
    private long uploaded;

    /**
     * 是否发送过fast扩展消息
     */
    private AtomicBoolean isSendFastMessage = new AtomicBoolean(false);
    private AtomicBoolean isSendBitFieldMessage = new AtomicBoolean(false);
    /**
     * 该peer已有的分片
     */
    @Setter
    private BitSet havePieces;

    @Getter
    private final String ip;
    @Getter
    private final Integer port;
    /**
     * TOOD get_peers 会返回一个token 做种时需要
     */
    private String token;

    private final String type; // "IPv4" 或 "IPv6"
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
    private Long lastReceiveTime;
    /**
     * 网络交互连接
     */
    @Setter
    @Getter
    private Channel channel;

    /**
     * 当前正在请求的pieceIndex+blockIndex的请求时间
     * 15秒则清除
     */
    private ConcurrentHashMap<Long, Long> pieceBlockRequestTimestampMap = new ConcurrentHashMap<>();

//    /**
//     * 当前正在请求的piece
//     */
//    private Piece currentPiece;

    /**
     * 该peer快速扩展的值
     * 参考资料 https://www.bittorrent.org/beps/bep_0006.html
     */
    @Getter
    private FastExtendedInfo fastExtendedInfo = new FastExtendedInfo();

    /**
     * 该节点的metadata扩展支持信息
     */
    @Getter
    private MetadataExtendInfo metadataExtendInfo = new MetadataExtendInfo();

    /**
     * 对方节点扩展支持信息
     */
    @Getter
    @Setter
    private PeerExtendedSupportInfo peerExtendedSupportInfo;
    /**
     * 对面的状态
     */
    @Getter
    private final PeerSessionInfo peerSessionInfo = new PeerSessionInfo();
    /**
     * 上一次交互的时间
     */
    @Getter
    @Setter
    private long lifeTime;
    /**
     * 本机的状态
     */
    @Getter
    private final PeerSessionInfo mySessionInfo = new PeerSessionInfo();
    /**
     * 是否握手已完成
     */
    private final AtomicBoolean isHandShakeDone = new AtomicBoolean(false);
    /**
     * 是否metadata扩展握手已完成
     */
    private final AtomicBoolean isMetadataHandShakeDone = new AtomicBoolean(false);

    /**
     * bitfield 一般为空，只有在metadataInfo不存在时，会临时缓存在peer节点中
     */
    @Setter
    private byte[] bitfield;

    public boolean isMetadataHandShakeDone() {
        return this.isMetadataHandShakeDone.get();
    }

    public void metadataHandShakeDone() {
        this.isMetadataHandShakeDone.set(true);
        pieceManager.getTask().emitEvent(new PeerMetadataHandshakeSuccessEvent(this, getTask()));
    }

    public boolean isHandShakeDone() {
        return this.isHandShakeDone.get();
    }

    public void handShakeDone() {
        this.isHandShakeDone.set(true);
        pieceManager.getTask().emitEvent(new PeerConnectedEvent(this, getTask()));

    }


    public void initHavePieces() {
        if (this.havePieces != null) {
            return;
        }
        if (this.pieceManager.getMetadataInfo() == null) {
            return;
        }
        int pieceCount = this.pieceManager.getMetadataInfo().getPieceCount();
        if (this.fastExtendedInfo.getHaveAll()) {

            this.havePieces = new BitSet(pieceCount);
            this.havePieces.set(1, pieceCount);
        } else if (this.fastExtendedInfo.getHaveNone()) {
            this.havePieces = new BitSet(pieceCount);
        } else if (this.bitfield != null) {
            this.havePieces = BitfieldUtils.toBitSet(this.bitfield, pieceCount);
        }

        this.bitfield = null;

    }

    /**
     * 请求pieceBlock
     */
    public void onRequestPieceBlock(int pieceIndex, int blockIndex) {
        pieceBlockRequestTimestampMap.put((long) pieceIndex << 32 | blockIndex, System.currentTimeMillis());
        this.emitEvent(new BlockRequestedEvent(this, getTask(), pieceIndex, blockIndex));
    }


    /**
     * 请求pieceBlock完成
     */
    public void onReceivedPieceBlock(int pieceIndex, int blockIndex, int blockLength) {
        pieceBlockRequestTimestampMap.remove((long) pieceIndex << 32 | blockIndex);
        this.emitEvent(new BlockReceivedEvent(this, getTask(), pieceIndex, blockIndex));
        this.pieceManager.getTask().emitDownloadData(blockLength);
    }

    private Task getTask() {
        return pieceManager.getTask();
    }

    public void checkPieceBlockRequestTimeout() {
        pieceBlockRequestTimestampMap.entrySet().removeIf(entry -> {
            long timestamp = entry.getValue();
            return System.currentTimeMillis() - timestamp > 15 * 1000;
        });
    }

    /**
     * 获取该peer剩余能获取的数量（目前设置了16个并发
     */
    public int getRestPieceBlockRequestCount() {

        int size = 16 - pieceBlockRequestTimestampMap.size();
        return size > 0 ? size : 0;
    }

    public MetadataInfo getMetaInfo() {
        if (metadataPieceManager != null && metadataPieceManager.getMetadataInfo() != null) {
            return metadataPieceManager.getMetadataInfo();
        }

        if (pieceManager != null && pieceManager.getMetadataInfo() != null) {
            return pieceManager.getMetadataInfo();
        }
        return null;
    }

    //TODO 尝试次数
    //TODO 是否已连接


    public Peer(byte[] fileNodeId, String ip, Integer port, String type) {
        this.fileNodeId = fileNodeId;
        this.ip = ip;
        this.port = port;
        this.type = type;
    }

    public static Peer parse(byte[] nodeData, byte[] infoHashBytes) {
        //ipv4
        if (nodeData.length <= 6) {
            String ip = String.format("%d.%d.%d.%d",
                    nodeData[0] & 0xFF, nodeData[1] & 0xFF,
                    nodeData[2] & 0xFF, nodeData[3] & 0xFF);
            int port = ((nodeData[4] & 0xFF) << 8) | (nodeData[5] & 0xFF);
            return new Peer(infoHashBytes, ip, port, "IPv4");
        } else {
            String ip = String.format("%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x",
                    nodeData[0] & 0xFF, nodeData[1] & 0xFF,  // 第一组(16位)
                    nodeData[2] & 0xFF, nodeData[3] & 0xFF,  // 第二组
                    nodeData[4] & 0xFF, nodeData[5] & 0xFF,  // 第三组
                    nodeData[6] & 0xFF, nodeData[7] & 0xFF,  // 第四组
                    nodeData[8] & 0xFF, nodeData[9] & 0xFF,  // 第五组
                    nodeData[10] & 0xFF, nodeData[11] & 0xFF,  // 第六组
                    nodeData[12] & 0xFF, nodeData[13] & 0xFF,  // 第七组
                    nodeData[14] & 0xFF, nodeData[15] & 0xFF   // 第八组
            );
            int port = ((nodeData[16] & 0xFF) << 8) | (nodeData[17] & 0xFF);
            return new Peer(infoHashBytes, ip, port, "IPv6");

        }
    }

    public int compareTo(Peer o) {
        //对比ip和port
        return ip.compareTo(o.getIp()) + port.compareTo(o.getPort());
    }

    public String toString() {
        return String.format("%s:%s,infoHash:%s", ip, port, ByteUtils.bytes2HexString(fileNodeId));
    }

    /**
     * 发送初始化消息 fast扩展 bitfield unchoke interested
     */
    public void sendInitMessage() {
        boolean isWrite = false;
        // 发送bitfield消息
        this.initHavePieces();
        if (!isHandShakeDone()) {
            return;
        }
        PieceManager pieceManager = this.getPieceManager();
        if (!pieceManager.getVerifyed().get()) {
            return;
        }
        //支持快速扩展
        // 发送fast扩展消息 have none / have all
        if (!isSendFastMessage.get() && getPeerExtendedSupportInfo().getSupportFastExtension()) {

            if (pieceManager.isHaveAll()) {
                log.info("发送至peer:{},fast扩展消息:have all", getIp());
                this.channel.write(PeerMessage.createHaveAllMessage());
            }
            if (pieceManager.isHaveNone()) {
                log.info("发送至peer:{},fast扩展消息:have none", getIp());
                this.channel.write(PeerMessage.createHaveNoneMessage());
            }
            isSendFastMessage.set(true);
        }
        if (!isSendBitFieldMessage.get()) {
            ByteBuf bitfieldMessage = PeerMessage.createBitfieldMessage(pieceManager);
            log.info("发送至peer:{},bitfield 消息", getIp());
            this.channel.write(bitfieldMessage);
            isSendBitFieldMessage.set(true);
        }

        // 自身有数据则unchoke
        if (this.mySessionInfo.getIsChoked() && pieceManager.getDownloadedPieces().get() > 0) {
            log.info("发送 peer:{} unchoke message", getIp());
            this.channel.write(PeerMessage.createUnchokeMessage());
            this.mySessionInfo.setIsChoked(false);
        }
        // 对方有没有的数据则发送interested
        if (!this.mySessionInfo.getIsInterested() && isInterested()) {
            log.info("发送 peer :{} interested message", getIp());
            this.channel.write(PeerMessage.createInterestedMessage());
            this.mySessionInfo.setIsInterested(true);
        }


//        if (isWrite) {
        channel.flush();
//        }

    }

    /**
     * 判断是否感兴趣 TODO 待确认
     */
    private boolean isInterested() {
        // 1. 前置校验：空值/异常场景直接返回 false
        PieceManager pieceManager = this.getPieceManager();
        BitSet localHavePiece = pieceManager.getHavePieces();
        BitSet peerHavePiece = havePieces;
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
     *TODO  待确认
     * haveAll 和bitField 应该只累计一次
     * @param pieceIndex pieceIndex
     */
    public void markPieceAvailable(int pieceIndex) {
        log.info("peer:{},标记分片 {} 为可用", ip, pieceIndex);
        if (!this.fastExtendedInfo.getHaveAll()) {
            havePieces.set(pieceIndex);
            this.pieceManager.onPieceExist(pieceIndex);
        }
    }


    /**
     * 当peer断开连接时
     * TODO 待确认
     */
    public void onDisconnect() {
        log.info("peer:{}断开连接", ip);
        for (int i = 0; i < this.pieceManager.getMetadataInfo().getPieceCount(); i++) {
            if (this.havePiece(i) || this.fastExtendedInfo.getHaveAll()) {
                this.pieceManager.onPieceNotExist(i);
            }
        }
        this.emitEvent(new PeerDisconnectedEvent(this,getTask()));
    }

    public boolean havePiece(int index) {
        if (this.fastExtendedInfo.getHaveAll()) {
            return true;
        }

        if (havePieces != null) {
            return havePieces.get(index);
        }
        return false;

    }

    /**
     * 处理该peer 请求分片消息
     */
    public void handleRequestPieceMessage(byte[] payload) {
        ByteBuf buf = Unpooled.wrappedBuffer(payload);
        int pieceIndex = buf.readInt();
        int blockOffset = buf.readInt();
        int blockLength = buf.readInt();

        log.debug("peer:{},请求分片:{},分片块索引:{},分片块长度:{}", ip, pieceIndex, blockOffset, blockLength);

        this.emitEvent(new BlockRequestedByPeerEvent(this, pieceIndex, blockOffset, blockLength));
        pieceManager.uploadPieceBlockData(this, pieceIndex, blockOffset, blockLength);
        this.pieceManager.getTask().emitUploadData(blockLength);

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

}
