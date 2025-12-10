package com.torrent4j.manager;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.Piece;
import com.torrent4j.model.TorrentFile;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.PeerMessage;
import com.torrent4j.utils.TorrentUtils;
import io.netty.buffer.ByteBuf;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 分片管理器
 * 优先级	策略	目的
 * 最高	「进度优先（End Game）」	下载已完成 80%+ 的 Piece（仅剩少量 Block），快速凑齐完整 Piece；
 * 次高	「稀缺优先（Rarest First）」	优先下载网络中副本最少的 Piece，避免因某个 Piece 稀缺导致最终卡壳；
 * 保底	「随机补充」	若所有 Piece 稀缺度相近，随机选少量 Piece 避免过度聚焦；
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
    @Getter
    private BitSet havePieces;
    /**
     * 正在请求的分片（所有peer 共享）
     */
    private BitSet requestedPieces;
    /**
     * 已下载的分片数量
     */
    @Getter
    private AtomicInteger downloadedPieces;
    /**
     * 所有的piece列表
     */
    private final ConcurrentHashMap<Integer, Piece> pieces;
    /**
     * 保存资源的infoHash的字节数组
     */
    private byte[] infoHashBytes;


    /**
     *
     * 文件保存位置
     */
    @Getter
    private final File savePath;

    /**
     * 最大同时请求的分片数量
     */
    private final int MAX_ACTIVE_PIECES = 16;


    /**
     * 单线程池 用于文件的写入/校验文件
     */
    private final ExecutorService singleThreadPool = Executors.newSingleThreadExecutor();
    /**
     * 已完成的分片
     */
    private final LinkedBlockingQueue<Piece> completedPieces = new LinkedBlockingQueue<>(100);
    /**
     * 是否校验完成
     */
    @Getter
    private AtomicBoolean verifyed = new AtomicBoolean(false);


    @Getter
    private final Task task;

    protected PieceManager(Task task, String infoHash, File savePathFile) {
        this.infoHashBytes = ByteUtils.hex2Bytes(infoHash);
        this.savePath = savePathFile;
        this.task = task;
        this.pieces = new ConcurrentHashMap<>();
    }

    protected PieceManager(Task task, String infoHash, String savePath) {
        this(task, infoHash, new File(savePath));
    }

    /**
     * 初始化 metadataInfo  => 检查文件
     *
     * @param metadataInfo 元数据
     */
    public synchronized void init(MetadataInfo metadataInfo) {
        this.metadataInfo = metadataInfo;
        this.requestedPieces = new BitSet(metadataInfo.getPieceCount());
        //检测文件piece是否存在

        singleThreadPool.submit(() -> {
            TorrentUtils.FileVerifyResult fileVerifyResult = TorrentUtils.verifyFile(this.getSavePath(), metadataInfo);
            this.havePieces = fileVerifyResult.getHavePieces();
            this.downloadedPieces = fileVerifyResult.getDownloadedPieces();
            this.onlyLog(metadataInfo, fileVerifyResult);

            //初始化所有piece
            for (int i = 0; i < metadataInfo.getPieceCount(); i++) {
                Piece piece = new Piece(i, PeerMessage.calculatePieceActualLength(i, metadataInfo.getPieceLength(), metadataInfo.getTotalLength()));
                if (havePieces.get(i)) {
                    piece.getIsStore().set(true);
                }
                pieces.put(i, piece);
            }

            //校验完成
            this.verifyed.set(true);
            this.task.getPeersConnectionManager().batchOperation(Peer::sendInitMessage);
        });
    }

    /**
     * 用于调试
     */
    private void onlyLog(MetadataInfo metadataInfo, TorrentUtils.FileVerifyResult fileVerifyResult) {
        if (metadataInfo.getPieceCount() - this.downloadedPieces.intValue() < 10) {
            for (int i = 0; i < metadataInfo.getPieceCount(); i++) {
                if (!fileVerifyResult.getHavePieces().get(i)) {
                    log.info("分片 {} 错误!", i);
                }
            }
        }
    }

    /**
     * 一个piece从peer集群中出现
     *
     * @param pieceIndex pieceIndex
     */
    public void onPieceExist(int pieceIndex) {

        pieces.get(pieceIndex).getPeersHaveAmount().incrementAndGet();

    }

    /**
     * 一个piece从peer集群中消失
     *
     * @param pieceIndex pieceIndex
     */
    public void onPieceNotExist(int pieceIndex) {
        pieces.get(pieceIndex).getPeersHaveAmount().decrementAndGet();
    }

    /**
     * 选择需要下载的分片
     */
    public synchronized void selectActivePieces() {
        for (int i = 0; i < metadataInfo.getPieceCount(); i++) {
            if (!havePieces.get(i) && !requestedPieces.get(i)) {
                requestedPieces.set(i);
            }
            if (pieces.keySet().size() >= MAX_ACTIVE_PIECES) {
                return;
            }
        }
    }


    private void onPieceCompleted(int pieceIndex) {
        Piece piece = pieces.get(pieceIndex);

        if (!piece.verifyHash(metadataInfo.getPieceSha1(pieceIndex))) {
            log.error("分片 {} 校验失败!", pieceIndex);
            return;
        }

        //标记piece完成
        havePieces.set(pieceIndex);
        //标记该piece已经没有请求了
        requestedPieces.clear(pieceIndex);
        downloadedPieces.incrementAndGet();
        log.info("分片 {}/{} 下载完成! ({}%%)\n",
                downloadedPieces.get(), metadataInfo.getPieceCount(),
                (downloadedPieces.get() * 100) / metadataInfo.getPieceCount());
        try {
            completedPieces.put(piece);
            singleThreadPool.submit(this::checkPiecesFlush);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    private void checkPiecesFlush() {
        if ((metadataInfo.getPieceCount() - downloadedPieces.intValue()) > 16 && !(completedPieces.size() >= 16)) {
            return;
        }
        List<Piece> pieces = new ArrayList<>();
        completedPieces.drainTo(pieces, 100);
        //将piece批量写入
        List<TorrentFile> files = this.metadataInfo.getFiles();

        files.forEach(file -> {
            pieces.forEach(v -> {
                try {
                    file.writePieceData(v, this);
                } catch (Exception e) {
                    log.error("写入文件失败!", e);
                }
                //表示已经写入
                v.getIsStore().set(true);
                //释放内存
                v.setData(null);
            });

        });


    }

    public void onBlockReceived(int pieceIndex, int offset, byte[] data) {
        // 这里实现分片数据组装和验证

        Piece piece = pieces.get(pieceIndex);
        int blockIndex = offset / (16 * 1024);
        log.debug("收到分片 {} 的块数据, 偏移: {}, 大小: {},第{}/{}块,{}%", pieceIndex, offset, data.length, blockIndex, metadataInfo.getPieceLength() / (16 * 1024) - 1, piece.getCompletedRate() * 100);
        piece.storeBlock(offset, data);
        if (piece.isComplete()) {
            this.onPieceCompleted(pieceIndex);
        }

    }

    public boolean canRequestMore() {
        return downloadedPieces.get() < metadataInfo.getPieceCount();
    }


    public void markPieceAvailable(int pieceIndex) {
        // 当收到have消息时调用
        log.info("标记分片 " + pieceIndex + " 为可用");
    }

    public boolean isHaveAll() {
        return havePieces.cardinality() == metadataInfo.getPieceCount();
    }

    public boolean isHaveNone() {
        return havePieces.isEmpty();
    }

    /**
     * 更新bitfield
     *
     * @param bitfield
     */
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
        // 判断元数据是否初始化
        if (this.metadataInfo == null) {
            return null;
        }
        if (!this.verifyed.get()) {
            return null;
        }
        //下载首先是选择正在下载中的并且当前peer存在的
        //没有则获取新的piece下载（通过挑选算法


        //获取正在下载的piece
        List<Piece> list = new ArrayList<>(pieces.values().stream()
                .filter(v -> !v.isComplete())
                .filter(v -> v.getIsDownloading().get())

                .toList());

        list.sort(Comparator.comparingDouble(Piece::getCompletedRate).reversed());

        //需要下载的piece
        list.sort(Comparator.comparingInt(v -> v.getPeersHaveAmount().intValue()));


        List<ByteBuf> bufList = new ArrayList<>();

        int index = 0;
        while (true) {
            if (peer.getRestPieceBlockRequestCount() <= 0) {
                break;
            }

            //获取piece
            Piece piece;
            if (index >= list.size()) {
                piece = this.findNewPiece(peer);
                if (piece == null) {
                    //没有可下载的piece了（至少对于该peer来说
                    break;
                }
            } else {
                piece = list.get(index++);
            }
            if (!peer.havePiece(piece.getIndex())) {
                continue;
            }
            //获取piece的下一个块
            while (true) {
                if (peer.getRestPieceBlockRequestCount() <= 0) {
                    break;
                }
                Integer nextDownloadBlockIndex = piece.getNextDownloadBlockIndex();
                if (nextDownloadBlockIndex == null) break;
                if (peer.getRestPieceBlockRequestCount() <= 0) {
                    //直接返回
                    return bufList;
                } else {
                    piece.setBlockRequesting(nextDownloadBlockIndex);
                    peer.onRequestPieceBlock(piece.getIndex(), nextDownloadBlockIndex);
                    piece.getIsDownloading().set(true);
                    log.info("请求分片块: pieceIndex: {}, blockIndex: {}", piece.getIndex(), nextDownloadBlockIndex);
                    bufList.add(PeerMessage.createRequestPieceMessage(piece.getIndex(), nextDownloadBlockIndex, peer.getMetaInfo().getTotalLength(), peer.getMetaInfo().getPieceLength()));
                }
            }

        }
        return bufList;
    }

    /**
     * 寻找下一个新的需要下载的piece
     * 优先级	策略	目的
     * 最高	「进度优先（End Game）」	下载已完成 80%+ 的 Piece（仅剩少量 Block），快速凑齐完整 Piece；
     * 次高	「稀缺优先（Rarest First）」	优先下载网络中副本最少的 Piece，避免因某个 Piece 稀缺导致最终卡壳；
     * 保底	「随机补充」	若所有 Piece 稀缺度相近，随机选少量 Piece 避免过度聚焦；
     *
     * @param peer
     * @return
     */
    private Piece findNewPiece(Peer peer) {
        //获取没有正在下载的piece
        List<Piece> list = new ArrayList<>(pieces.values().stream()
                .filter(v -> !v.isComplete())
                .filter(v -> !v.getIsDownloading().get())
//                .filter(v -> v.getPeersHaveAmount().get() > 0)
                .filter(v -> peer.havePiece(v.getIndex()))
                .toList());

        list.sort(Comparator.comparingInt(v -> v.getPeersHaveAmount().intValue()));
        if (!list.isEmpty()) {
            return list.get(0);
        }
        return null;


    }

    public Integer getOneNotHavePieceIndex(Peer peer) {
        if (peer.getFastExtendedInfo().getHaveAll()) {
            return null;
        }
        for (int i = 0; i < metadataInfo.getPieceCount(); i++) {
            if (havePieces.get(i)) {
                if (!peer.havePiece(i)) {
                    return i;
                }
            }
        }
        return null;
    }
}
