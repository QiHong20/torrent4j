package com.torrent4j.manager;

import com.torrent4j.dht.model.MetadataPieceInfo;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.Task;
import com.torrent4j.utils.BencodingParser;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.PeerMessage;
import com.torrent4j.utils.TorrentUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 描述metainfo的分片管理（下载上传
 */
@Slf4j
public class MetadataPieceManager {
    /**
     * metadata文件保存位置
     */
    private final File savePath;
    /**
     * metainfo大小
     */
    @Getter
    private int metadataSize = -1;
    /**
     * piece大小 规定只有16KB，最后一片可能小于
     */
    @Getter
    private final int pieceSize = 16 * 1024;
    @Setter
    private Task task;

//    /**
//     * piece索引和peerId => 尝试次数
//     */
//    @Getter
//    private ConcurrentHashMap<Integer, Map<String, Integer>> pieceIndex2PeerIdTryCount = new ConcurrentHashMap<>();
    /**
     * piece索引和peerId => 尝试次数
     */
    @Getter
    private ConcurrentHashMap<Integer, MetadataPieceInfo> pieceIndex2Info = new ConcurrentHashMap<>();

    /**
     * 当前已经有的piece
     */
    @Getter
    @Setter
    private BitSet havePieces;


    private AtomicBoolean haveMetadata = new AtomicBoolean(false);


    @Getter
    private final String infoHash;


    @Getter
    @Setter
    private MetadataInfo metadataInfo;

    public MetadataPieceManager(String infoHash, File savePath) {
        this.infoHash = infoHash;
        this.savePath = savePath;
        //判断是否已存在。有的话则调用setMetadataSize 方法初始化
    }

    public MetadataPieceManager(String infoHash, String savePath) {
        this(infoHash, new File(savePath));
    }


    public synchronized void setMetadataSize(int metadataSize) {
        if (this.metadataSize > 0) {
            // 已初始化
            return;
        }
        this.metadataSize = metadataSize;

        //初始化pieces bitset
        int pieceAmount = ((int) (metadataSize / pieceSize)) + (metadataSize % pieceSize == 0 ? 0 : 1);
        havePieces = new BitSet(pieceAmount);

        for (int i = 0; i < pieceAmount; i++) {
            pieceIndex2Info.put(i, new MetadataPieceInfo(i));
        }

    }

    /**
     * 获取几个（按照metadata扩展握手协商reqq来确定）请求metadata piece 分片数组 <br>
     * 内部维护缺少哪些piece 没有则返回空数组，表示已经全部获取
     *
     * @param peer 当前需要获取的peer
     */
    public List<ByteBuf> getRequestMetadataPieceMessages(Peer peer) {

        //TODO 维护一个动态的请求队列，避免重复请求
        //尝试初始化metadataSize
        if (metadataInfo == null && this.metadataSize < 0) {
            if (peer.getMetadataExtendInfo().getMetadataSize() > 0) {
                this.setMetadataSize(peer.getMetadataExtendInfo().getMetadataSize());
            }
        }
        //目前先简单的顺序获取
        List<MetadataPieceInfo> list = new java.util.ArrayList<>(pieceIndex2Info.values().stream().filter(v -> !v.isComplete()).toList());
        list.sort(Comparator.comparingInt(a -> a.getDownloadCount().intValue()));
        List<ByteBuf> byteBufList = new ArrayList<>();
        if (peer.getMetadataExtendInfo().getUtMetadata() <= 0) {
            return byteBufList;
        }
        for (int i = 0; i < Math.min(peer.getMetadataExtendInfo().getReqq(), list.size()); i++) {
            MetadataPieceInfo metadataPieceInfo = list.get(i);
            metadataPieceInfo.getDownloadCount().incrementAndGet();
            ByteBuf metadataPieceRequestMessage = PeerMessage.createMetadataPieceRequestMessage(peer.getMetadataExtendInfo().getUtMetadata(), metadataPieceInfo.getPieceIndex());
            byteBufList.add(metadataPieceRequestMessage);
        }
        log.info("请求 Metadata piece 数量: {}", byteBufList.size());
        return byteBufList;
    }

//    /**
//     * 获取count个未获取的piece索引（最小尝试次数，防止堆在同一个pieceIndex中）
//     * TODO 优化
//     *
//     * @param count
//     */
//    private List<Integer> getNotHavePiecesIndex(Peer peer, int count) {
////        pieceIndex2PeerIdTryCount
//        this.getHavePieces().nextClearBit(0)
//
//
//    }

    /**
     * 保存piece 数据
     */

    private synchronized void saveMetadataPieceData(Integer pieceIndex, byte[] pieceData, Peer peer) {
        if (this.haveMetadata.get()) {
            return;
        }

        MetadataPieceInfo metadataPieceInfo = pieceIndex2Info.get(pieceIndex);
        metadataPieceInfo.setPieceData(pieceData);
        metadataPieceInfo.setComplete(true);
        Collection<MetadataPieceInfo> values = pieceIndex2Info.values();

        //判断是否已经获取完毕
        if (values.stream().allMatch(MetadataPieceInfo::isComplete)) {

            //拼接数据，并且校验数据是否正确。不正确则丢弃重新获取

            if (TorrentUtils.verify(values.stream().map(MetadataPieceInfo::getPieceData).toList(), this.getInfoHash())) {
                //保存数据
                this.haveMetadata.set(true);

                ByteBuf buf = Unpooled.buffer(5);
                values.forEach(v -> buf.writeBytes(v.getPieceData()));

                byte[] bytes = ByteUtils.byteBuf2Bytes(buf);

                this.metadataInfo = new MetadataInfo(bytes);
                if (this.task != null) {
                    this.task.getPieceManager().init(this.metadataInfo);
                } else if (peer.getPieceManager() != null) {
                    peer.getPieceManager().init(this.metadataInfo);
                } else {
                    log.error("task is null");
                }

            } else {
                log.error("Metadata data 校验失败");
            }


        }

    }

    /**
     * 处理接受到的 Metadata 请求（请求、数据、reject) <br>
     * metadata 获取到后 metadatainfo !=null
     *
     * @param peer 发来数据的peer
     * @param data 数据Bencode包
     */
    public List<ByteBuf> handleReceivedMetadataDataMessage(Peer peer, byte[] data) {
        BencodingParser.BEncodeElement decode = BencodingParser.decode(data);
        if (decode instanceof BencodingParser.DictBEncodeElement infoMap) {
            if (infoMap.containsKey("msg_type")) {
                Integer msgType = BencodingParser.getInt(infoMap, "msg_type");
                Integer pieceIndex = BencodingParser.getInt(infoMap, "piece");
                //参考资料https://www.bittorrent.org/beps/bep_0009.html
                switch (msgType) {
                    case 0 -> {
                        //TODO 请求 request
                        //判断是否要返回数据，不返回在返回空，或者reject数据包
                        return null;
                    }
                    case 1 -> {
                        //数据 data
                        long totalSize = BencodingParser.getLong(infoMap, "total_size");
                        log.info("收到 Metadata piece: piece Index: {},totalSize:{}", pieceIndex, totalSize);
                        byte[] pieceBytes = infoMap.getRestBytes();
                        //缓存分片数据
                        this.saveMetadataPieceData(pieceIndex, pieceBytes, peer);
                        if (this.metadataInfo != null) {
                            //发送请求piece消息
                            return peer.getPieceManager().getRequestPieceMessages(peer);
                        } else {
                            return null;
                        }


                    }
                    case 2 -> {
                        // 拒绝 reject
                        log.info("收到拒绝 Metadata请求: piece: {}，bencode :{}", pieceIndex, new String(data));
                        return null;
                    }
                    default -> log.info("收到未知的 Metadata请求: {}", decode);
                }
            } else {
                log.info("收到未知的 Metadata请求: {}", decode);
            }
        } else {
            log.info("收到未知的 Metadata请求: {}", decode);
        }
        return null;
    }


}
