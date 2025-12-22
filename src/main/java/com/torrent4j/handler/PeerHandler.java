package com.torrent4j.handler;

import com.torrent4j.contants.MetadataExtendContants;
import com.torrent4j.dht.DhtManager;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PendingPeer;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.taskevent.BlockRequestedByPeerEvent;
import com.torrent4j.model.PexMessageItem;
import com.torrent4j.model.message.send.*;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.PeerMessageDecode;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Slf4j
public class PeerHandler {
    private final Peer peer;

    public PeerHandler(Peer peer) {
        this.peer = peer;
    }


    /**
     * 扩展协议消息<br>
     * 扩展协议 metadata<br>
     * <a href="https://www.bittorrent.org/beps/bep_0010.html">参考资料</a>
     *
     * @param payload subType 后面的具体数据
     */
    public void onMetadataExtendMessage(byte[] payload) {
        if (!peer.isConnecting()) {
            return;
        }
        int subType = payload[0];
        byte[] data = new byte[payload.length - 1];
        System.arraycopy(payload, 1, data, 0, data.length);
        switch (subType) {
            // 0 = 扩展握手
            case 0:
                // 保存metadata握手信息
                this.handleMetadataHandShakeMessage(data);

                this.checkMetadataInfoAndSetStatus();
                break;

            default:
                //我方的metadata消息类型
                if (Objects.equals(subType, MetadataExtendContants.utMetadataId)) {
                    this.onMetadataExtendOperationMessage(data);

                    peer.requestMorePiece();
                } else if (Objects.equals(subType, MetadataExtendContants.utPex)) {
                    log.debug("收到utPex消息，{}：{}", peer.getIp(), peer.getPort());
                    // 处理utPex
                    this.onMetadataUtPexMessage(data);
                } else {
                    log.debug("未知metadata消息类型: {}", subType);
                }
                break;
        }

    }


    /**
     * 处理接受到的 Metadata 操作请求（请求、数据、reject) <br>
     * metadata 获取到后 metadatainfo !=null
     *
     * @param data 数据Bencode包
     */
    public void onMetadataExtendOperationMessage(byte[] data) {

        BEncodeElement decode = BEncodeParser.decode(data);
        if (decode instanceof DictBEncodeElement infoMap) {
            if (infoMap.containsKey("msg_type")) {
                Integer msgType = BEncodeParser.getInt(infoMap, "msg_type");
                Integer pieceIndex = BEncodeParser.getInt(infoMap, "piece");
                //参考资料https://www.bittorrent.org/beps/bep_0009.html
                switch (msgType) {
                    // 请求 request
                    case 0 -> this.onMetadataPieceRequestMessage(pieceIndex);
                    case 1 -> this.onMetadataPieceDataMessage(infoMap, pieceIndex);
                    case 2 -> {
                        // 拒绝 reject
                        log.info("收到拒绝 Metadata请求: piece: {}，bencode :{}", pieceIndex, new String(data));
                    }
                    default -> log.info("收到未知的 Metadata请求: {}", decode);
                }
            } else {
                log.info("收到未知的 Metadata请求: {}", decode);
            }
        } else {
            log.info("收到未知的 Metadata请求: {}", decode);
        }
    }

    /**
     * 收到metadata pieceData 消息
     */
    private void onMetadataPieceDataMessage(DictBEncodeElement infoMap, Integer pieceIndex) {
        //数据 data
        long totalSize = BEncodeParser.getLong(infoMap, "total_size");
        log.info("收到 Metadata piece: piece Index: {},totalSize:{}", pieceIndex, totalSize);
        byte[] pieceBytes = infoMap.getRestBytes();
        //缓存分片数据
        peer.getMetadataPieceManager().onMetadataPieceData(pieceIndex, pieceBytes, peer);
        if (peer.getMetadataInfo() != null) {
            //发送请求piece消息
            List<TorrentRequestMessage> requestPieceMessages = peer.getPieceManager().getRequestPieceMessages(peer);
            requestPieceMessages.forEach(this::writeAndFlush);
            flush();


        }
    }

    /**
     * 处理 Metadata piece 请求
     *
     * @param pieceIndex 请求的pieceIndex
     */
    private void onMetadataPieceRequestMessage(Integer pieceIndex) {

        log.info("peer:{} 请求metadata piece data，pieceIndex is {}", peer.getIp(), pieceIndex);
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
    public void handleMetadataHandShakeMessage(byte[] data) {
        BEncodeElement decode = BEncodeParser.decode(data);
        log.info("收到Metadata扩展握手消息: {}", decode);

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
            peer.metadataHandShakeReceived();
        }
        if (!peer.isMetadataHandShakeDone()) {
            if (peer.isSupportMetadataExtension()) {
                // 发送 metadata 扩展信息
//                this.writeAndFlush(PeerMessageEncode.createMetadataHandshakeMessage(peer));
                this.writeAndFlush(new TorrentMetadataHandshakeMessage(peer));
            }
        }
    }

    public void onMetadataUtPexMessage(byte[] utPexData) {
        List<PexMessageItem> pexMessageItemList = PeerMessageDecode.decodePexMessage(utPexData);
//        for (PexMessageItem pexMessageItem : pexMessageItemList) {
//            if (pexMessageItem.isDropped()) {
//                log.info("dropped peer:ip:{},port:{} ", pexMessageItem.getIp(), pexMessageItem.getPort());
//            }
//            else{
//                log.info("new peer:ip:{},port:{} ", pexMessageItem.getIp(), pexMessageItem.getPort());
//            }
//        }
        TaskManager taskManager = peer.getTask().getTaskManager();

        if (taskManager != null) {
            pexMessageItemList.stream()
                    .filter(v -> !v.isDropped())
                    //TODO 判断当前是否加密（优先选择当前配置的加密模式的peer
                    .forEach(v -> taskManager.getDhtManager()
                            .addPendingPeer(new PendingPeer(peer.getFileNodeId(), v.getIpBytes(), v.getPortBytes())));
        }

    }

    /**
     * 检测是否需要修改非阻塞和感兴趣
     */
    public void checkMetadataInfoAndSetStatus() {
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
        log.debug("收到peer:{} Choke消息,节点阻塞", peer.getIp());
        peer.getPeerSessionInfo().setIsChoked(true);
    }

    public void onUnchokeMessage() {
        log.debug("收到peer:{} Unchoke消息, 节点非阻塞", peer.getIp());

        peer.getPeerSessionInfo().setIsChoked(false);
        //尝试请求
        peer.requestMorePiece();
    }

    public void onInterestedMessage() {
        log.debug("收到peer:{} Interested消息", peer.getIp());
        peer.getPeerSessionInfo().setIsInterested(true);
    }

    public void onNotInterestedMessage() {
        log.debug("收到peer:{} NotInterested消息", peer.getIp());

        peer.getPeerSessionInfo().setIsInterested(false);
    }

    public void onHaveMessage(byte[] payload) {
        int pieceIndex = ByteBuffer.wrap(payload).getInt();
        this.onHave(pieceIndex);
    }

    public void onHave(int pieceIndex) {
        log.debug("收到peer:{} Have 消息: {}", peer.getIp(), pieceIndex);
        peer.markPieceAvailable(pieceIndex);
        peer.sendInitMessage();
    }

    public void onBitfieldMessage(byte[] payload) {
        this.onBitfield(payload);
    }

    public void onBitfield(byte[] bitfieldData) {
        log.debug("收到peer:{} Bitfield消息", peer.getIp());
        peer.setBitfield(bitfieldData);
        peer.initHavePieces();
        peer.sendInitMessage();
    }

    /**
     * 处理该peer 请求分片消息
     */
    public void onRequestMessage(byte[] payload) {
        log.debug("收到peer:{} request消息", peer.getIp());

        ByteBuf buf = Unpooled.wrappedBuffer(payload);
        int pieceIndex = buf.readInt();
        int blockOffset = buf.readInt();
        int blockLength = buf.readInt();

        this.onRequest(pieceIndex, blockOffset, blockLength);

    }

    public void onRequest(int pieceIndex, int blockOffset, int blockLength) {
        log.debug("peer:{},请求分片:{},分片块索引:{},分片块长度:{}", peer.getIp(), pieceIndex, blockOffset, blockLength);
        this.peer.getTask().emitEvent(new BlockRequestedByPeerEvent(peer, pieceIndex, blockOffset, blockLength));
        peer.getPieceManager().uploadPieceBlockData(peer, pieceIndex, blockOffset, blockLength);
    }

    /**
     * 处理piece消息
     *
     * @param payload piece消息负载
     */
    public void onPieceMessage(byte[] payload) {
        if (!peer.getPieceManager().isVerified()) {
            log.error("还未检测完文件数据");
            return;
        }
        log.debug("收到peer:{} piece数据消息", peer.getIp());

        ByteBuffer buffer = ByteBuffer.wrap(payload);
        //pieceIndex
        int pieceIndex = buffer.getInt();
        //block offset
        int offset = buffer.getInt();
        byte[] blockData = new byte[payload.length - 8];
        buffer.get(blockData);

        this.onPiece(pieceIndex, offset, blockData);
    }

    /**
     * 处理piece消息
     */
    public void onPiece(int pieceIndex, int offset, byte[] blockData) {
        if (!peer.getPieceManager().isVerified()) {
            log.error("还未检测完文件数据");
            return;
        }
        log.debug("收到peer:{} piece数据消息", peer.getIp());

        peer.onReceivedPieceBlock(pieceIndex, offset / (16 * 1024), blockData.length);
        peer.getPieceManager().onBlockReceived(pieceIndex, offset, blockData);
        this.peer.getUploaded().addAndGet(blockData.length);
        peer.requestMorePiece();
    }


    public void onCancelMessage(byte[] payload) {
        log.debug("收到peer:{} cancel消息", peer.getIp());
        ByteBuffer buffer = ByteBuffer.wrap(payload)
                .order(ByteOrder.BIG_ENDIAN);
        int pieceIndex = buffer.getInt();  // 读取 4 字节 → pieceIndex

        this.onCancel(pieceIndex);
    }

    public void onCancel(int pieceIndex) {
        log.debug("收到peer:{} cancel消息", peer.getIp());
        //TODO 取消上传队列中的piece
    }

    /**
     * type =9  dht port  扩展消息，相当于这个peer的某个端口也是dht的node
     */
    public void onDhtPortMessage(byte[] payload) {
        int port = ByteUtils.bytes2Int(payload) & 0xffff;
        this.onDhtPort(port);

    }

    public void onDhtPort(int port) {
        log.debug("收到peer:{} DhtPort  message:{}", peer.getIp(), port);
        TaskManager taskManager = peer.getTask().getTaskManager();
        if (taskManager != null) {
            DhtManager dhtManager = taskManager.getDhtManager();
            //仅发送ping
            dhtManager.asyncPing(peer.getIp(), port);
        }

    }

    public void onSuggestMessage(byte[] payload) {
        //TODO 提高优先级
        ByteBuffer buffer = ByteBuffer.wrap(payload)
                .order(ByteOrder.BIG_ENDIAN);
        int pieceIndex = buffer.getInt();  // 读取 4 字节 → pieceIndex

        this.onSuggest(pieceIndex);
    }


    public void onSuggest(int pieceIndex) {
        log.debug("收到peer:{} suggest消息，推荐的pieceIndex:{}", peer.getIp(), pieceIndex);
        //TODO
    }

    public void onHaveAllMessage() {
        log.debug("收到peer:{}Have All消息", peer.getIp());
        peer.getFastExtendedInfo().setHaveAll(true);
    }

    public void onHaveNoneMessage() {
        log.debug("收到peer:{} Have None消息", peer.getIp());
        peer.getFastExtendedInfo().setHaveNone(true);

    }

    public void onRejectMessage(byte[] payload) {
        // 1. 封装 ByteBuffer，指定大端序（BT 协议强制）
        ByteBuffer buffer = ByteBuffer.wrap(payload)
                .order(ByteOrder.BIG_ENDIAN);
        int pieceIndex = buffer.getInt();  // 读取 4 字节 → pieceIndex
        int blockOffset = buffer.getInt();  // 读取 4 字节 → blockIndex（偏移量）
        int length = buffer.getInt();      // 读取 4 字节 → 块长度

        this.onReject(pieceIndex, blockOffset, length);

    }

    public void onReject(int pieceIndex, int blockOffset, int length) {
        log.debug("收到peer:{} 拒绝请求 | pieceIndex={}, blockIndex={}, length={}", peer.getIp(), pieceIndex, blockOffset / length, length);

        //TODO
    }


    public void onAllowFastMessage(byte[] payload) {
        log.debug("收到peer:{} 允许快速消息", peer.getIp());
        //TODO
    }

    public void onAllowFast(int pieceIndex) {
        log.debug("收到peer:{} 允许快速消息", peer.getIp());
        //TODO
    }
}
