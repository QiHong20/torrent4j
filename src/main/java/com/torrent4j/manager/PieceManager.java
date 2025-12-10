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
    private BitSet havePieces;
    /**
     * 请求的分片
     */
    private BitSet requestedPieces;
    /**
     * 已下载的分片数量
     */
    @Getter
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
    private AtomicBoolean verifyed = new AtomicBoolean(false);


    @Getter
    private final Task task;

    protected PieceManager(Task task, String infoHash, File savePathFile) {
        this.infoHashBytes = ByteUtils.hex2Bytes(infoHash);
        this.savePath = savePathFile;
        this.task = task;
        this.activePieces = new ConcurrentHashMap<>();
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
//        this.havePieces = new BitSet(metadataInfo.getPieceCount());
//        this.downloadedPieces = new AtomicInteger(0);
        //检测文件piece是否存在

        singleThreadPool.submit(() -> {
            TorrentUtils.FileVerifyResult fileVerifyResult = TorrentUtils.verifyFile(this.getSavePath(), metadataInfo);
            this.havePieces = fileVerifyResult.getHavePieces();
            this.downloadedPieces = fileVerifyResult.getDownloadedPieces();
            if (metadataInfo.getPieceCount() - this.downloadedPieces.intValue() < 10) {
                for (int i = 0; i < metadataInfo.getPieceCount(); i++) {
                    if (!fileVerifyResult.getHavePieces().get(i)) {
                        log.info("分片 {} 错误!", i);
                    }
                }
            }
            //校验完成
            this.verifyed.set(true);
//            this.task.getPeersConnectionManager().broadcastMessage(PeerMessage.createBitfieldMessage(this.havePieces), v -> {
//                log.info("发送bitfield 消息");
//                //已经握手成功的
//                return v.getIsHandShakeDone().get();
//            });
//            if (Objects.equals(metadataInfo.getPieceCount(), this.downloadedPieces.intValue())) {
//                log.info("发送haveAll message");
//                this.task.getPeersConnectionManager().broadcastMessage(PeerMessage.createHaveAllMessage(), v -> {
//                    //已经握手成功的&& metadata扩展握手成功的
//                    return v.getIsHandShakeDone().get() && v.getIsMetadataHandShakeDone().get();
//                });
//            }
//            log.info("发送unchoke message");
//            this.task.getPeersConnectionManager().broadcastMessage(PeerMessage.createUnchokeMessage(), v -> {
//                //已经握手成功的&& metadata扩展握手成功的
//                return v.getIsHandShakeDone().get();
//            });

        });

    }

    /**
     * 判断是否需要选择分片
     *
     */
    public void checkSelectPieces() {
        if (activePieces.values().size() >= MAX_ACTIVE_PIECES) {
            return;
        }
        this.selectActivePieces();
    }

    /**
     * 选择需要下载的分片
     */
    public synchronized void selectActivePieces() {
        for (int i = 0; i < metadataInfo.getPieceCount(); i++) {
            if (!havePieces.get(i) && !requestedPieces.get(i)) {

                Piece piece = new Piece(i, PeerMessage.calculatePieceActualLength(i, metadataInfo.getPieceLength(), metadataInfo.getTotalLength()));
                activePieces.put(i, piece);
                requestedPieces.set(i);
            }
            if (activePieces.keySet().size() >= MAX_ACTIVE_PIECES) {
                return;
            }
        }
    }


    private void onPieceCompleted(int pieceIndex) {
        Piece piece = activePieces.get(pieceIndex);

        if (!piece.verifyHash(metadataInfo.getPieceSha1(pieceIndex))) {
            log.error("分片 {} 校验失败!", pieceIndex);
            return;
        }


        havePieces.set(pieceIndex);
        requestedPieces.clear(pieceIndex);
        activePieces.remove(pieceIndex);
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
            });

        });


    }

    public void onBlockReceived(int pieceIndex, int offset, byte[] data) {
        // 这里实现分片数据组装和验证

        Piece piece = activePieces.get(pieceIndex);
        int blockIndex = offset / (16 * 1024);
        log.debug("收到分片 {} 的块数据, 偏移: {}, 大小: {},第{}/{}块,{}%", pieceIndex, offset, data.length, blockIndex + 1, metadataInfo.getPieceLength() / (16 * 1024), piece.getCompletedRate() * 100);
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

        this.checkSelectPieces();

        if (activePieces.isEmpty()) {
            return null;
        }
        List<ByteBuf> bufList = new ArrayList<>();
        for (Piece piece : this.activePieces.values()) {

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
                    log.info("请求分片块: pieceIndex: {}, blockIndex: {}", piece.getIndex(), nextDownloadBlockIndex);
                    bufList.add(PeerMessage.createRequestPieceMessage(piece.getIndex(), nextDownloadBlockIndex, peer.getMetaInfo().getTotalLength(), peer.getMetaInfo().getPieceLength()));
                }
            }

        }
        return bufList;
    }
}
