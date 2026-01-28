package com.torrent4j.model;

import com.torrent4j.dht.DhtManager;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.enums.PeerSource;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.event.BlockRequestedByPeerEvent;
import com.torrent4j.manager.event.PeerMetadataHandshakeSuccessEvent;
import com.torrent4j.manager.event.TorrentPeerStatusEvent;
import com.torrent4j.model.message.send.*;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.PeerMessageDecode;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import lombok.extern.slf4j.Slf4j;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

@Slf4j
public class PeerHandler {
    private final Peer peer;

    public PeerHandler(Peer peer) {
        this.peer = peer;
    }

    /**
     * 收到metadata pieceData 消息
     */
    protected void onMetadataPieceDataMessage(DictBEncodeElement infoMap, Integer pieceIndex) {
        //数据 data
        long totalSize = BEncodeParser.getLong(infoMap, "total_size");
//        log.info("收到 Metadata piece: piece Index: {},totalSize:{}", pieceIndex, totalSize);
        byte[] pieceBytes = infoMap.getRestBytes();
        //缓存分片数据
        peer.getMetadataPieceManager().onMetadataPieceData(pieceIndex, pieceBytes, peer);
        if (peer.getMetadataInfo() != null) {
            //发送请求 piece消息
            peer.requestMorePiece();
            peer.flush();
        }
    }

    /**
     * 处理 Metadata piece 请求
     *
     * @param pieceIndex 请求的pieceIndex
     */
    protected void onMetadataPieceRequestMessage(Integer pieceIndex) {

        log.info("peer:{} 请求metadata piece data，pieceIndex is {}", peer.getIpPort(), pieceIndex);
        if (peer.getMetadataInfo() == null) {
//            this.writeAndFlush(PeerMessageEncode.createMetadataRejectMessage(peer, pieceIndex));
            this.writeAndFlush(new TorrentMetadataRejectMessage(peer, pieceIndex));
            return;
        }


        byte[] data = peer.getMetadataInfo().getMetadataBytes();
        byte[] pieceData = Arrays.copyOfRange(data, pieceIndex * (16 * 1024), Math.min(((pieceIndex + 1) * (16 * 1024)), data.length));
//        this.writeAndFlush(PeerMessageEncode.createMetadataPieceMessage(peer, pieceIndex, pieceData));
        this.writeAndFlush(new TorrentMetadataPieceMessage(peer, pieceIndex, pieceData));


    }

    /**
     * 处理Metadata握手消息
     *
     * @param data subType后面的具体数据块
     */
    protected void onMetadataHandShakeMessage(byte[] data) {
        BEncodeElement decode = BEncodeParser.decode(data);
//        log.debug("收到Metadata扩展握手消息: {}", decode);
        if (peer.getMetadataExtendInfo() == null) {
            log.warn("peer:{} 没有MetadataExtendInfo", peer.getIpPort());
            return;
        }

        // peer的metadata信息保存
        if (decode instanceof DictBEncodeElement dictBEncodeElement) {
            Integer e = BEncodeParser.getInt(dictBEncodeElement, "e");
            peer.getMetadataExtendInfo().setE(e);
            peer.getMetadataExtendInfo().setV(BEncodeParser.getString(dictBEncodeElement, "v", StandardCharsets.UTF_8));
            peer.setClientName(peer.getMetadataExtendInfo().getV());
            peer.getMetadataExtendInfo().setMetadataSize(BEncodeParser.getInt(dictBEncodeElement, "metadata_size"));
            peer.getMetadataExtendInfo().setReqq(BEncodeParser.getInt(dictBEncodeElement, "reqq"));
            if (peer.getTask().getTaskManager().printPeerMessageLog()) {
                log.debug("peer{} 加密类型={},peer v={} peer metadata_size={},peer reqq={}", peer.getIpPort(), e, peer.getMetadataExtendInfo().getV(), peer.getMetadataExtendInfo().getMetadataSize(), peer.getMetadataExtendInfo().getReqq());
            }
            if (dictBEncodeElement.get("m") instanceof DictBEncodeElement mDictBEncodeElement) {
                peer.getMetadataExtendInfo().setUtMetadata(BEncodeParser.getInt(mDictBEncodeElement, "ut_metadata"));
                if (mDictBEncodeElement.containsKey("ut_pex")) {
                    peer.getMetadataExtendInfo().setUtPex(BEncodeParser.getInt(mDictBEncodeElement, "ut_pex"));
                }
//                log.debug("peer utMetadata={},utPex={}", peer.getMetadataExtendInfo().getUtMetadata(), peer.getMetadataExtendInfo().getUtPex());
            }
            peer.metadataHandShakeReceived();
        }
        if (!peer.isMetadataHandShakeDone()) {
            if (peer.isSupportMetadataExtension()) {
                // 发送 metadata 扩展信息
//                this.writeAndFlush(PeerMessageEncode.createMetadataHandshakeMessage(peer));
                this.writeAndFlush(new TorrentMetadataHandshakeMessage(peer));
                peer.metadataHandShakeSent();
            }
            this.peer.emitEvent(new PeerMetadataHandshakeSuccessEvent(peer, peer.getTask()));
        }
        this.checkMetadataInfoAndSetStatus();
    }


    protected void onMetadataUtPexMessage(byte[] utPexData) {
        List<PexMessageItem> pexMessageItemList = PeerMessageDecode.decodePexMessage(utPexData);
        TaskManager taskManager = peer.getTask().getTaskManager();

        //未打开 utPex
        if (!taskManager.isEnableUtPex()) {
            return;
        }
        pexMessageItemList.stream()
                .filter(v -> !v.isDropped())
                .forEach(v -> {
                    PendingPeer pendingPeer = new PendingPeer(ConnectionRole.CLIENT, PeerSource.PEX, peer.getFileNodeId(), v.getIpBytes(), v.getPortBytes());
                    taskManager.getDhtManager().addPendingPeer(pendingPeer);
                });

    }


    /**
     * 检测是否需要修改非阻塞和感兴趣
     */
    private void checkMetadataInfoAndSetStatus() {
        if (!peer.isMetadataHandShakeDone()) {
            return;
        }
        peer.sendInitMessage();


        if (peer.getMetadataInfo() == null) {

            List<TorrentMetadataRequestPieceMessage> requestMetadataPieceMessages = peer.getMetadataPieceManager().getRequestMetadataPieceMessages(peer);

            for (TorrentMetadataRequestPieceMessage byteBuf : requestMetadataPieceMessages) {
                this.write(byteBuf);
            }
            this.flush();
        }


    }

    private void writeAndFlush(TorrentMessage data) {
        if (!peer.isConnecting()) {
            return;
        }
        peer.writeAndFlush(data);
    }

    private void write(TorrentMessage data) {
        if (!peer.isConnecting()) {
            return;
        }
        peer.write(data);
    }

    private void flush() {
        if (!peer.isConnecting()) {
            return;
        }
        peer.flush();
    }

    public void onChokeMessage() {
//        log.debug("收到peer:{} Choke消息,节点阻塞", peer.getIpPort());
        peer.getPeerSessionInfo().setIsChoked(true);
        // 清除当前peer正在请求的
//        peer.clearPieceBlockRequest();
        peer.emitEvent(new TorrentPeerStatusEvent(peer, peer.getTask()));
    }

    public void onUnchokeMessage() {
//        log.debug("收到peer:{} Unchoke消息, 节点非阻塞", peer.getIpPort());

        peer.getPeerSessionInfo().setIsChoked(false);
        peer.emitEvent(new TorrentPeerStatusEvent(peer, peer.getTask()));
        //尝试请求更多的 piece
        peer.requestMorePiece();
        this.flush();
    }

    public void onInterestedMessage() {
//        log.debug("收到peer:{} Interested消息", peer.getIpPort());
        peer.getPeerSessionInfo().setIsInterested(true);
        peer.emitEvent(new TorrentPeerStatusEvent(peer, peer.getTask()));
        peer.sendInitMessage();
    }

    public void onNotInterestedMessage() {
//        log.debug("收到peer:{} NotInterested消息", peer.getIpPort());
        peer.getPeerSessionInfo().setIsInterested(false);
        peer.emitEvent(new TorrentPeerStatusEvent(peer, peer.getTask()));
    }


    public void onHave(int pieceIndex) {
//        log.debug("收到peer:{} Have 消息: {}", peer.getIpPort(), pieceIndex);
        getSession().markPieceAvailable(pieceIndex);
        peer.sendInitMessage();
    }


    public void onBitfield(byte[] bitfieldData) {
//        log.debug("收到peer:{} Bitfield消息", peer.getIpPort());
        getSession().setBitfield(bitfieldData);
        getSession().initHavePieces();
        peer.sendInitMessage();
    }

    public PeerSession getSession() {
        return peer.getSession();
    }



    public void onRequest(int pieceIndex, int blockOffset, int blockLength) {
//        log.debug("peer:{},请求分片:{},分片块索引:{},分片块长度:{}", peer.getIpPort(), pieceIndex, blockOffset / (16 * 1024), blockLength);
        this.peer.getTask().emitEvent(new BlockRequestedByPeerEvent(peer, pieceIndex, blockOffset, blockLength));
        //判断是否请求过这个pieceBlock,请求过则返回reject
        peer.checkChokeInterestStatus();
        if (peer.getSession().getMySessionInfo().getIsChoked()) {
            return;
        }

        //检测是否需要choke对方
        //如果对方当前session的uploadad > 一个piece
        // 保存到请求队列，等待全局上传调度器调度上传
        getSession().addPendingBlockRequest(pieceIndex, blockOffset, blockLength);

    }


    /**
     * 处理piece消息
     */
    public void onPiece(int pieceIndex, int offset, byte[] blockData) {
        if (!peer.getPieceManager().isVerified()) {
            log.error("还未检测完文件数据");
            return;
        }
        if (blockData.length == 0) {
            return;
        }
        peer.getPieceManager().onBlockReceived(peer, pieceIndex, offset / (16 * 1024), blockData);
        peer.onReceivedPieceBlock(pieceIndex, offset / (16 * 1024), blockData.length);
        // 增加下载量（节点统计
        this.peer.addDownloaded(blockData.length);

        peer.requestMorePiece();
        this.flush();
    }


    public void onCancelMessage(byte[] payload) {
//        log.debug("收到peer:{} cancel消息", peer.getIpPort());
        ByteBuffer buffer = ByteBuffer.wrap(payload)
                .order(ByteOrder.BIG_ENDIAN);
        int pieceIndex = buffer.getInt();  // 读取 4 字节 → pieceIndex

        this.onCancel(pieceIndex);
    }

    public void onCancel(int pieceIndex) {
        log.debug("收到peer:{} cancel消息", peer.getIpPort());
        //TODO 取消上传队列中的piece
    }


    /**
     * type =9  dht port  扩展消息，相当于这个peer的某个端口也是dht的node
     */
    public void onDhtPort(int port) {
        log.debug("收到peer:{} DhtPort  message:{}", peer.getIpPort(), port);
        TaskManager taskManager = peer.getTask().getTaskManager();
        if (taskManager != null) {
            DhtManager dhtManager = taskManager.getDhtManager();
            //仅发送 ping
            dhtManager.asyncPing(peer.getIp(), port);
        }

    }


    public void onSuggest(int pieceIndex) {
        //TODO 提高优先级
//        log.debug("收到peer:{} suggest消息，推荐的pieceIndex:{}", peer.getIpPort(), pieceIndex);
    }

    public void onHaveAllMessage() {
//        log.debug("收到peer:{} Have All消息", peer.getIpPort());
        peer.getFastExtendedInfo().setHaveAll(true);
        peer.sendInitMessage();
    }

    public void onHaveNoneMessage() {
//        log.debug("收到peer:{} Have None消息", peer.getIpPort());
        peer.getFastExtendedInfo().setHaveNone(true);
        getSession().initHavePieces();

    }


    public void onReject(int pieceIndex, int blockOffset, int length) {
        int blockIndex = blockOffset / length;
        log.debug("收到peer:{} 拒绝请求 | pieceIndex={}, blockIndex={}, length={}", peer.getIpPort(), pieceIndex, blockIndex, length);
        peer.getPieceManager().onPeerBlockReject(peer, pieceIndex, blockIndex);
        peer.onRejectPieceBlock(pieceIndex, blockIndex);
        //TODO
    }


    public void onAllowFast(int pieceIndex) {
        log.debug("收到peer:{} 允许快速消息:{}", peer.getIpPort(), pieceIndex);
        getSession().onAllowFast(pieceIndex);
        peer.requestMorePiece();
    }

    public void onMetadataRejectMessage(Integer pieceIndex) {
        log.debug("收到peer:{} MetadataReject消息", peer.getIp());
    }

    /**
     * 收到心跳包
     */
    public void updateActiveTime() {
        if (getSession() == null) {
            return;
        }
        getSession().updateActiveTime();
    }
}
