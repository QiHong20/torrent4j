package com.torrent4j.manager;

import com.torrent4j.model.Metainfo;
import com.torrent4j.model.Piece;
import com.torrent4j.utils.ByteUtils;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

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
    private final Metainfo metainfo;
    /**
     * 已有的分片
     */
    private final BitSet havePieces;
    /**
     * 已有的分片
     */
    private final BitSet requestedPieces;
    /**
     * 已下载的分片数量
     */
    private final AtomicInteger downloadedPieces;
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
    private final String savePath;

    public PieceManager(Metainfo metainfo, String infoHash, String savePath) {
        this.infoHashBytes = ByteUtils.hex2Bytes(infoHash);
        this.savePath = savePath;
        this.metainfo = metainfo;
        this.havePieces = new BitSet(metainfo.getPieceCount());
        this.requestedPieces = new BitSet(metainfo.getPieceCount());
        this.downloadedPieces = new AtomicInteger(0);
        this.activePieces = new ConcurrentHashMap<>();
    }



    public synchronized int getNextPieceToDownload() {
        for (int i = 0; i < metainfo.getPieceCount(); i++) {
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
                downloadedPieces.get(), metainfo.getPieceCount(),
                (downloadedPieces.get() * 100) / metainfo.getPieceCount());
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
        return downloadedPieces.get() < metainfo.getPieceCount();
    }

    public List<Integer> getNeededPieces() {
        List<Integer> needed = new ArrayList<>();
        for (int i = 0; i < metainfo.getPieceCount(); i++) {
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
        for (int i = 0; i < Math.min(bitfield.length, metainfo.getPieceCount()); i++) {
            if (bitfield[i]) {
                markPieceAvailable(i);
            }
        }
    }

    public void onChoked() {
        log.info("被对方阻塞，暂停请求");
    }

    public void onUnchoked() {
        log.info("对方取消阻塞，可以请求数据");
    }
}
