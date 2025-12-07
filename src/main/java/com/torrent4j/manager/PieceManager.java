package com.torrent4j.manager;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.Piece;
import com.torrent4j.model.Task;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 分片管理器
 */
@Slf4j
public class PieceManager {

    /**
     * 存储的元数据
     */
    @Getter
    @Setter
    private MetadataInfo metadataInfo;
    /**
     * 已有的分片
     */
    private BitSet havePieces;
    /**
     * 已有的分片
     */
    private BitSet requestedPieces;
    /**
     * 已下载的分片数量
     */
    private AtomicInteger downloadedPieces;
    /**
     * 正在请求的分片
     */
    private final ConcurrentHashMap<Integer, Piece> activePieces;
    /**
     * 保存资源的infoHash的字节数组
     */
    private byte[] infoHashBytes;
    /**
     *
     * 文件保存位置
     */
    private final File savePath;


    @Getter
    @Setter
    private Task task;

    public PieceManager(String infoHash, File savePathFile) {
        this.infoHashBytes = ByteUtils.hex2Bytes(infoHash);
        this.savePath = savePathFile;

        this.activePieces = new ConcurrentHashMap<>();
    }

    public PieceManager(String infoHash, String savePath) {
        this(infoHash, new File(savePath));
    }

    /**
     * 初始化
     *
     * @param metadataInfo 元数据
     */
    public void init(MetadataInfo metadataInfo) {
        this.metadataInfo = metadataInfo;
        this.havePieces = new BitSet(metadataInfo.getPieceCount());
        this.requestedPieces = new BitSet(metadataInfo.getPieceCount());
        this.downloadedPieces = new AtomicInteger(0);
    }


    public synchronized int getNextPieceToDownload() {
        for (int i = 0; i < metadataInfo.getPieceCount(); i++) {
            if (!havePieces.get(i) && !requestedPieces.get(i)) {
                requestedPieces.set(i);
                return i;
            }
        }
        return -1; // 没有需要下载的分片
    }

    public void onPieceCompleted(int pieceIndex) {
        havePieces.set(pieceIndex);
        requestedPieces.clear(pieceIndex);
        activePieces.remove(pieceIndex);
        downloadedPieces.incrementAndGet();

        System.out.printf("分片 %d/%d 下载完成! (%d%%)\n",
                downloadedPieces.get(), metadataInfo.getPieceCount(),
                (downloadedPieces.get() * 100) / metadataInfo.getPieceCount());
    }

    public void onBlockReceived(int pieceIndex, int begin, byte[] data) {
        // 这里实现分片数据组装和验证
        System.out.printf("收到分片 %d 的块数据, 偏移: %d, 大小: %d\n",
                pieceIndex, begin, data.length);

        // 简化处理：直接标记为完成（实际应该验证哈希）
        if (begin == 0) { // 假设收到第一个块就完成
            onPieceCompleted(pieceIndex);
        }
    }

    public boolean canRequestMore() {
        return downloadedPieces.get() < metadataInfo.getPieceCount();
    }

    public List<Integer> getNeededPieces() {
        List<Integer> needed = new ArrayList<>();
        for (int i = 0; i < metadataInfo.getPieceCount(); i++) {
            if (!havePieces.get(i)) {
                needed.add(i);
            }
        }
        return needed;
    }

    public void markPieceAvailable(int pieceIndex) {
        // 当收到have消息时调用
        log.info("标记分片 " + pieceIndex + " 为可用");
    }

    public void updateBitfield(boolean[] bitfield) {
        for (int i = 0; i < Math.min(bitfield.length, metadataInfo.getPieceCount()); i++) {
            if (bitfield[i]) {
                markPieceAvailable(i);
            }
        }
    }


    /**
     * 获取几个 piece  请求分片数组 <br>
     * 内部维护缺少哪些piece 没有则返回空数组，表示已经全部获取
     * TODO 待优化
     *
     * @param peer 当前需要获取的peer
     */
    public List<ByteBuf> getRequestPieceMessages(Peer peer) {

        // 判断是否被阻塞
        if (peer.getPeerSessionInfo().getIsChoked()) {
            return null;
        }

//TODO


        return null;
    }
}
