package com.torrent4j.manager;

import com.torrent4j.manager.event.TorrentMetadataReceivedEvent;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.MetadataPieceInfo;
import com.torrent4j.model.Peer;
import com.torrent4j.model.message.send.TorrentMetadataRequestPieceMessage;
import com.torrent4j.utils.ByteUtils;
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
    @Getter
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
    @Getter
    private final Task task;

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


    protected MetadataPieceManager(Task task, String infoHash, File savePath) {
        this.infoHash = infoHash;
        this.savePath = savePath;
        this.task = task;
        //判断是否已存在。有的话则调用setMetadataSize 方法初始化
    }

    protected MetadataPieceManager(Task task, String infoHash, String savePath) {
        this(task, infoHash, new File(savePath));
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

    public MetadataInfo getMetadataInfo() {
        if (getTask() == null) {
            return null;
        }
        return getTask().getMetadataInfo();
    }


    /**
     * 获取几个（按照metadata扩展握手协商reqq来确定）请求metadata piece 分片数组 <br>
     * 内部维护缺少哪些piece 没有则返回空数组，表示已经全部获取
     *
     * @param peer 当前需要获取的peer
     */
    public List<TorrentMetadataRequestPieceMessage> getRequestMetadataPieceMessages(Peer peer) {

        //TODO 维护一个动态的请求队列，避免重复请求
        //尝试初始化metadataSize
        if (getMetadataInfo() == null && this.metadataSize < 0) {
            if (peer.getMetadataExtendInfo().getMetadataSize() > 0) {
                this.setMetadataSize(peer.getMetadataExtendInfo().getMetadataSize());
            }
        }
        //目前先简单的顺序获取
        List<MetadataPieceInfo> list = new java.util.ArrayList<>(pieceIndex2Info.values().stream().filter(v -> !v.isComplete()).toList());
        list.sort(Comparator.comparingInt(a -> a.getDownloadCount().intValue()));
        List<TorrentMetadataRequestPieceMessage> byteBufList = new ArrayList<>();
        if (peer.getMetadataExtendInfo().getUtMetadata() <= 0) {
            return byteBufList;
        }
        for (int i = 0; i < Math.min(peer.getMetadataExtendInfo().getReqq(), list.size()); i++) {
            MetadataPieceInfo metadataPieceInfo = list.get(i);
            metadataPieceInfo.getDownloadCount().incrementAndGet();
//            ByteBuf metadataPieceRequestMessage = PeerMessageEncode.createMetadataPieceRequestMessage(peer.getMetadataExtendInfo().getUtMetadata(), metadataPieceInfo.getPieceIndex());
            byteBufList.add(new TorrentMetadataRequestPieceMessage(peer, peer.getMetadataExtendInfo().getUtMetadata(), metadataPieceInfo.getPieceIndex()));
        }
        log.info("请求 Metadata piece 数量: {}", byteBufList.size());
        return byteBufList;
    }

    /**
     * 保存piece 数据
     */

    public synchronized void onMetadataPieceData(Integer pieceIndex, byte[] pieceData, Peer peer) {
        if (this.haveMetadata.get()) {
            return;
        }

        MetadataPieceInfo metadataPieceInfo = pieceIndex2Info.get(pieceIndex);
        metadataPieceInfo.setPieceData(pieceData);
        metadataPieceInfo.setComplete(true);
        Collection<MetadataPieceInfo> metadataPieceInfos = pieceIndex2Info.values();

        //判断是否已经获取完毕
        if (metadataPieceInfos.stream().allMatch(MetadataPieceInfo::isComplete)) {

            //拼接数据，并且校验数据是否正确。不正确则丢弃重新获取

            if (TorrentUtils.verify(metadataPieceInfos.stream().map(MetadataPieceInfo::getPieceData).toList(), this.getInfoHash())) {
                //保存数据
                this.haveMetadata.set(true);

                ByteBuf buf = Unpooled.buffer(5);
                metadataPieceInfos.forEach(v -> buf.writeBytes(v.getPieceData()));

                byte[] bytes = ByteUtils.copyByteBuf2Bytes(buf);

                MetadataInfo metadataInfo = MetadataInfo.getMetadataInfo(bytes);
                task.setMetadataInfo(metadataInfo);
                metadataInfo.setDefaultFilePriority(task.getTaskConfig().getDefaultFilePriority());
                metadataInfo.setFilePriorities(task.getTaskConfig().getFilePriorities());
                if (!task.getTaskConfig().isOnlyFetchMagnet()) {
                    peer.getPieceManager().init();
                }
                //缓存 metadata至缓存目录
                task.getTaskManager().cacheMetadataFile(metadataInfo);
                task.emitEvent(new TorrentMetadataReceivedEvent(task, MetadataInfo.getMetadataInfo(bytes)));

            } else {
                log.error("Metadata data 校验失败");
                //TODO 判断是否丢弃重新获取
            }


        }

    }


}
