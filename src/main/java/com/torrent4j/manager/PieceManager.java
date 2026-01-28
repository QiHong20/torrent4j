package com.torrent4j.manager;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.google.common.cache.Weigher;
import com.google.common.collect.Maps;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.enums.FilePriority;
import com.torrent4j.enums.PeerSource;
import com.torrent4j.enums.PiecePriority;
import com.torrent4j.manager.event.*;
import com.torrent4j.model.*;
import com.torrent4j.model.message.send.TorrentPieceMessage;
import com.torrent4j.model.message.send.TorrentRequestMessage;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.TorrentUtils;
import com.torrent4j.utils.TorrentVerifyUtils;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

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
    private final ConcurrentHashMap<Integer, Piece> pieces = new ConcurrentHashMap<>();

    /**
     * 缓存的piece（用于上传<br
     * key= pieceIndex
     * value = pieceData
     *
     */
    private final LoadingCache<Integer, byte[]> pieceCache;

    /**
     * 保存资源的infoHash的字节数组
     */
    @Getter
    private final byte[] infoHashBytes;
    /**
     *
     * 文件保存位置
     */
    @Getter
    private final File savePath;

    /**
     * 单线程池 用于文件的写入/校验文件 (文件相关的所有操作)
     */
    private final ExecutorService fileOperationSingleThreadPool = Executors.newSingleThreadExecutor();


    /**
     * 已完成的分片
     */
    private final LinkedBlockingQueue<Piece> waitFlushPieces = new LinkedBlockingQueue<>(100);
    /**
     * 是否校验完成
     */
    @Getter
    private final AtomicBoolean verified = new AtomicBoolean(false);

    /**
     * 下载的字节数
     */
    @Getter
    private final AtomicLong downloadedLength = new AtomicLong(0);

    @Getter
    private final AtomicLong uploadedLength = new AtomicLong(0);
    /**
     *
     */
    private final Map<String, Map<Integer, Set<Integer>>> peer2RequestingPieceBlocks = new ConcurrentHashMap<>();

    @Getter
    private final Task task;

    /**
     * 上次保存资源的时间
     */
    private final AtomicLong lastResumeTime = new AtomicLong(0);

    /**
     * 需要下载的总大小
     */
    @Getter
    private long needDownloadLength = 0;

    protected PieceManager(Task task, String infoHash, File savePathFile) {
        this.infoHashBytes = ByteUtils.hex2Bytes(infoHash);
        this.savePath = savePathFile;
        this.task = task;
        pieceCache = getCacheLoading();
    }

    private LoadingCache<Integer, byte[]> getCacheLoading() {
        return CacheBuilder.newBuilder()
                //最大权重 此处权重用字节数量代替
                //TODO 暂时缓存100M
                .maximumWeight(1024 * 100 * 1024)
                //计算权重 - 获取resource字节
                .weigher((Weigher<Integer, byte[]>) (s, resource) -> resource.length)
                .build(new CacheLoader<>() {

                    @Override
                    public byte[] load(Integer pieceIndex) throws Exception {

                        if (!havePieces.get(pieceIndex)) {
                            return null;
                        }
                        byte[] data = getPieceCache(pieceIndex);
                        if (data != null) {
                            return data;
                        }
                        Callable<byte[]> runnable = () -> TorrentUtils.getPieceData(getMetadataInfo(), savePath, pieceIndex);
                        Future<byte[]> submit = fileOperationSingleThreadPool.submit(runnable);
                        return submit.get();
                    }

                });
    }

    protected PieceManager(Task task, String infoHash, String savePath) {
        this(task, infoHash, new File(savePath));
    }

    /**
     * 获取拥有及忽略的bitset
     */
    public BitSet getHaveAndIgnorePiece() {

        BitSet clone = (BitSet) havePieces.clone();
        clone.or(getIgnoreBitSet());

        return clone;
    }

    public BitSet getIgnoreBitSet() {
        BitSet bitSet = new BitSet(getMetadataInfo().getPieceCount());

        pieces.values()
                .stream().filter(v -> v.getPriority() == PiecePriority.IGNORE)
                .forEach(v -> bitSet.set(v.getIndex()));
        return bitSet;
    }

    /**
     * 初始化 metadataInfo  => 检查文件
     *
     */
    public synchronized void init() {
        MetadataInfo metadataInfo = getTask().getMetadataInfo();
        if (metadataInfo == null) {
            return;
        }
        this.requestedPieces = new BitSet(metadataInfo.getPieceCount());
        //检测文件piece是否存在

        //查找本地resume文件，有则通过resume文件初始化,没有则检查文件初始化
        File file = new File(getSavePath(), metadataInfo.getName());
        File resumeFile = task.getResumeFile();
        //单文件
        if (file.exists() && resumeFile.exists()) {
            //单文件
            if (metadataInfo.getFiles().size() == 1) {
                this.verifyFromResumeFile(resumeFile, metadataInfo);
            }
            //多文件
            else {
                for (TorrentFile metadataInfoFile : metadataInfo.getFiles()) {
                    if (metadataInfoFile.getPriority() == FilePriority.IGNORE) {
                        continue;
                    }
                    File fullPath = metadataInfoFile.getFullPath(getSavePath(), metadataInfo.getName());
                    if (!fullPath.exists()) {
                        fileOperationSingleThreadPool.submit(this::verifyFile);
                        return;
                    }
                }
                this.verifyFromResumeFile(resumeFile, metadataInfo);
            }


        } else {
            fileOperationSingleThreadPool.submit(this::verifyFile);
        }


    }

    /**
     * 从resume文件初始化
     *
     * @param resumeFile   resume文件
     * @param metadataInfo metadataInfo
     */
    private void verifyFromResumeFile(File resumeFile, MetadataInfo metadataInfo) {
        this.verified.set(false);
        this.generatePieces(metadataInfo);
        try (FileInputStream fis = new FileInputStream(resumeFile); BufferedInputStream bis = new BufferedInputStream(fis)) {
            TorrentResumeData torrentResumeData = TorrentResumeData.fromData(bis);
            this.havePieces = new BitSet(metadataInfo.getPieceCount());
            torrentResumeData.getCompletedPieces().forEach(v -> this.havePieces.set(v));
            this.downloadedPieces = new AtomicInteger(this.havePieces.cardinality());
            this.uploadedLength.set(torrentResumeData.getTotalUpload());

            torrentResumeData.getDownloadingPieces().forEach((pieceIndex, blockDataMap) -> {
                Piece piece = pieces.get(pieceIndex);
                if (blockDataMap != null) {
                    //已下载累计
                    blockDataMap.forEach((i, v) -> {
                        downloadedLength.addAndGet(v.length);
                        piece.storeBlock(i, v);
                    });
                    piece.setIsDownloading();
                }
            });

            this.initPieces();
            this.computeNeedDownloadLength();
            this.initFileCompleted(metadataInfo);

            //校验完成
            this.verified.set(true);
            for (PeerInfo activePeer : torrentResumeData.getActivePeers()) {
                task.connectToPeer(new PendingPeer(ConnectionRole.CLIENT, PeerSource.LOCAL_CACHE, metadataInfo.getInfoHash(), activePeer.getIp(), activePeer.getPort()));
            }

            this.task.emitEvent(new TorrentCheckedEvent(this.task));
            this.task.getTaskPeersManager().batchOperation(Peer::sendInitMessage);
            //判断是否完成下载，下载完成则发送完成消息
            if (this.torrentIsCompleted()) {
                task.emitEvent(new TorrentCompletedEvent(task, "verify file from resume file"));
            }


        } catch (IOException e) {
            log.error("resume file error", e);
            throw new RuntimeException(e);
        }
    }

    /**
     * 校验文件
     */
    public void verifyFile() {
        try {
            this.verified.set(false);

            MetadataInfo metadataInfo = getTask().getMetadataInfo();
            this.task.emitEvent(new TorrentCheckingEvent(this.task, 0D));

            this.generatePieces(metadataInfo);


            FileVerifyResult fileVerifyResult = TorrentVerifyUtils.verifyFile(
                    this,
                    pieces,
                    metadataInfo,
                    this::getPieceCache,
                    (progress) -> this.task.emitEvent(new TorrentCheckingEvent(this.task, progress))
                    , (pieceIndex) -> this.task.emitEvent(new TorrentPieceVerifiedEvent(this.task, pieceIndex))
            );
            this.havePieces = fileVerifyResult.getHavePieces();
            this.downloadedPieces = new AtomicInteger(this.havePieces.cardinality());
            this.checkPiecesFlush();
            this.onlyLog(metadataInfo, fileVerifyResult);

            this.initPieces();
            this.computeNeedDownloadLength();

            //初始化文件
            this.initFileCompleted(metadataInfo);

            this.saveResumeDataNow();
            //校验完成
            this.verified.set(true);
            this.task.emitEvent(new TorrentCheckedEvent(this.task));
            this.task.getTaskPeersManager().batchOperation(Peer::sendInitMessage);
            //判断是否完成下载，下载完成则发送完成消息
            if (this.torrentIsCompleted()) {
                task.emitEvent(new TorrentCompletedEvent(task, "verify file"));
            }
        } catch (Exception e) {
            log.error("文件校验异常", e);
            throw new RuntimeException(e);
        }
    }

    private void initPieces() {
        pieces.values().stream()
                .filter(v -> v.getPriority() != PiecePriority.IGNORE)
                .filter(v -> this.havePieces.get(v.getIndex()))
                .forEach(piece -> {
                    piece.setIsStore();
                    //已下载累计
                    downloadedLength.addAndGet(piece.getLength());
                });
    }

    private void computeNeedDownloadLength() {
        this.needDownloadLength = pieces.values().stream()
                .filter(v -> v.getPriority() != PiecePriority.IGNORE)
                .mapToLong(Piece::getLength)
                .sum();
    }

    public Piece getPiece(int pieceIndex) {
        return pieces.get(pieceIndex);
    }

    private Piece initPiece(MetadataInfo metadataInfo, long currentStart, long currentEnd, int i, int pieceActualLength) {
        List<Integer> fileIndexArr = new ArrayList<>();


        PiecePriority piecePriority = PiecePriority.IGNORE;
        for (TorrentFile file : metadataInfo.getFiles()) {
            long beginOfTorrent = file.getBeginOfTorrent();
            long endOfTorrent = file.getEndOfTorrent();
            if (currentStart <= endOfTorrent && currentEnd >= beginOfTorrent) {
                // 有交集的处理逻辑
                fileIndexArr.add(file.getIndex());
                if (file.getPriority().value > piecePriority.value) {
                    piecePriority = file.getPriority().getPiecePriority();
                }
            }
        }
        //分片优先级
        Piece piece = new Piece(i, pieceActualLength, fileIndexArr, piecePriority, metadataInfo);


        return piece;
    }


    /**
     * 初始化piece
     */
    private void generatePieces(MetadataInfo metadataInfo) {
        long currentStart = 0;
        //初始化所有分片
        for (int pieceIndex = 0; pieceIndex < metadataInfo.getPieceCount(); pieceIndex++) {
            //实际的分片大小
            int pieceActualLength = TorrentUtils.calculatePieceActualLength(pieceIndex, metadataInfo.getPieceLength(), metadataInfo.getTotalLength());

            long currentEnd = currentStart + pieceActualLength;
            Piece piece = this.initPiece(metadataInfo, currentStart, currentEnd, pieceIndex, pieceActualLength);

            pieces.put(pieceIndex, piece);
            currentStart = currentEnd;
        }
    }

    private void initFileCompleted(MetadataInfo metadataInfo) {
        for (TorrentFile file : metadataInfo.getFiles()) {
            if (file.getPriority() == FilePriority.IGNORE) {
                continue;
            }
            if (pieces.values().stream().noneMatch(v -> v.isWaitWriteThisFile(file.getIndex()))) {
                if (!file.isCompleted()) {
                    task.emitEvent(new TorrentFileCompletedEvent(task, file));
                }
                file.completeWrite();
            }

        }
    }

    /**
     * 用于调试
     */
    private void onlyLog(MetadataInfo metadataInfo, FileVerifyResult fileVerifyResult) {
        if (metadataInfo.getPieceCount() - this.downloadedPieces.intValue() < 10) {
            for (int i = 0; i < metadataInfo.getPieceCount(); i++) {
                if (!fileVerifyResult.getHavePieces().get(i)) {
                    log.debug("分片 {} 错误!", i);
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
        Piece piece = pieces.get(pieceIndex);
        if (piece != null) {
            piece.getPeersHaveAmount().incrementAndGet();
        }
    }

    /**
     * 一个piece从peer集群中消失
     *
     * @param pieceIndex pieceIndex
     */
    private void onPieceNotExist(int pieceIndex) {
        Piece piece = pieces.get(pieceIndex);
        if (piece != null) {
            piece.getPeersHaveAmount().decrementAndGet();
        }
    }

    /**
     * peer 断开连接时的后置操作
     */
    public synchronized void onPeerDisconnect(Peer peer) {
        if (getMetadataInfo() != null) {
            for (int i = 0; i < this.getMetadataInfo().getPieceCount(); i++) {
                if (peer.isUploadHavePiece(i)) {
                    this.onPieceNotExist(i);
                }
            }
            peer.clearIsUploadHavePiece();
        }
        Map<Integer, Set<Integer>> requestingPieceBlock = peer2RequestingPieceBlocks.get(peer.getIpPort());
        if (requestingPieceBlock == null) {
            return;
        }

        for (Map.Entry<Integer, Set<Integer>> entry : requestingPieceBlock.entrySet()) {
            Piece piece = pieces.get(entry.getKey());
            for (Integer blockIndex : entry.getValue()) {
                piece.setBlockNotRequest(blockIndex);
            }
        }
        peer2RequestingPieceBlocks.remove(peer.getIpPort());

    }


    public MetadataInfo getMetadataInfo() {
        if (getTask() == null) {
            return null;
        }
        return getTask().getMetadataInfo();
    }


    /**
     * 当 piece完成
     */
    private void onPieceCompleted(int pieceIndex) {
        fileOperationSingleThreadPool.submit(() -> {
            try {
                Piece piece = pieces.get(pieceIndex);
                if (piece.isStore()) {
                    return;
                }

                if (!piece.verifyHash(getMetadataInfo().getPieceSha1(pieceIndex))) {
                    log.error("分片 {} 校验失败!", pieceIndex);
                    this.task.emitEvent(new TorrentPieceVerifyFailedEvent(task, pieceIndex));
                    piece.reInit();
                    requestedPieces.clear(pieceIndex);
                    return;
                }

                this.task.emitEvent(new TorrentPieceVerifiedEvent(task, pieceIndex));


                //标记该 piece已经没有请求了
                requestedPieces.clear(pieceIndex);
                downloadedPieces.incrementAndGet();
                log.debug("分片{} 下载完成! ({}/{},{}%)", pieceIndex, pieceIndex + 1, getMetadataInfo().getPieceCount(), (downloadedPieces.get() * 100) / getMetadataInfo().getPieceCount());
                piece.setIsDownloadDone();

                try {
                    waitFlushPieces.put(piece);
                    this.checkPiecesFlush();
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            } catch (Exception e) {
                log.error("error is ", e);
                throw new RuntimeException(e);
            }
        });

    }

    private int getRestPieceCount() {
        return getMetadataInfo().getPieceCount() - (int) pieces.values().stream().filter(v -> v.getPriority() == PiecePriority.IGNORE).count();
    }

    private void checkPiecesFlush() {
        List<TorrentFile> files = this.getMetadataInfo().getFiles();

        //大于16块或者最后十六块时，每块都直接写入
        if (!(
                //完成数大于16
                (waitFlushPieces.size() >= 16)
                        //完成数等于总分片数
                        || (Objects.equals(havePieces.cardinality(), getMetadataInfo().getPieceCount()))
                        //或最后十六块
                        || (getRestPieceCount() - downloadedPieces.intValue() <= 16)
                        //或者一个文件句柄还没有拿到
                        || files.stream().noneMatch(v -> v.getRaf() != null)
                        //或者上一次写入时间已经过去了15秒
                        || getTask().getTaskManager().canFlushPiece()

        )) {
            return;
        }
        List<Piece> _completedPieces = new ArrayList<>();
        waitFlushPieces.drainTo(_completedPieces, 100);
        //将 piece批量写入

        files.stream()
                .filter(v -> v.getPriority() != FilePriority.IGNORE)
                .forEach(file -> {
                    for (Piece piece : _completedPieces) {
                        try {
                            file.writePieceData(piece, this);
                        } catch (Exception e) {
                            log.error("写入文件失败!", e);
                        }
                        if (piece.writtenDone() && !piece.isStore()) {
                            //如果该分片是边缘分片（该分片属于多个文件，则缓存该piece到本地）
                            if (piece.isBelongMoreFile()) {
                                this.cachePiece(piece);
                            }
                            //释放掉已经写入本地的分片
                            piece.setIsStore();
                            //标记 piece完成
                            havePieces.set(piece.getIndex());
                            this.task.getTaskPeersManager().newHave(piece.getIndex());

                        }
                    }

                    //判断文件是否写入完成，写入完成则关闭文件句柄
                    if (pieces.values().stream().noneMatch(v -> v.isWaitWriteThisFile(file.getIndex()))) {
                        if (!file.isCompleted()) {
                            task.emitEvent(new TorrentFileCompletedEvent(task, file));
                        }
                        file.completeWrite();
                    }
                });
        getTask().getTaskManager().flushPieceOnce();
        saveResumeData();
        if (this.torrentIsCompleted()) {
            task.emitEvent(new TorrentCompletedEvent(task, "flushing"));

        }

    }

    private boolean torrentIsCompleted() {
        return Objects.equals(getHaveAndIgnorePiece().cardinality(), getMetadataInfo().getPieceCount());
    }

    /**
     * 缓存分片数据到本地
     */
    public void cachePiece(Piece piece) {
        try {
            Files.write(new File(task.getCachePath(), task.getInfoHash() + "_" + piece.getIndex() + ".piece").toPath(), piece.getData());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * 获取缓存的分片数据
     */
    public byte[] getPieceCache(Integer pieceIndex) {
        if (!Files.exists(new File(task.getCachePath(), task.getInfoHash() + "_" + pieceIndex + ".piece").toPath())) {
            return null;
        }
        try {
            return Files.readAllBytes(new File(task.getCachePath(), task.getInfoHash() + "_" + pieceIndex + ".piece").toPath());
        } catch (IOException e) {
            return null;
        }
    }

    public void onBlockReceived(Peer peer, int pieceIndex, int blockIndex, byte[] data) {
        // 这里实现分片数据组装和验证
        Piece piece = pieces.get(pieceIndex);

        synchronized (piece) {
            if (task.getTaskManager().printPeerMessageLog()) {
                log.debug("收到{}的分片数据 {}:{}  大小: {},第{}/{}块,{}%", peer.getIpPort(), pieceIndex, blockIndex, data.length, blockIndex, getMetadataInfo().getPieceLength() / (16 * 1024) - 1, piece.getCompletedRate() * 100);
            }
            //重复获取的数据，直接退出，丢弃数据
            if (piece.isComplete()) {
                return;
            }
            //上报总下载数量
            this.task.emitEvent(new TorrentDownloadProgressEvent(task, this.downloadedLength.addAndGet(data.length), getMetadataInfo().getTotalLength()));
            piece.storeBlock(blockIndex, data);
            this.onResponsePeerBlock(peer, pieceIndex, blockIndex);
            if (piece.isDownloadDone()) {
                this.onPieceCompleted(pieceIndex);
            }
        }
    }


    public boolean isHaveAll() {
        return havePieces.cardinality() == getMetadataInfo().getPieceCount();
    }

    public boolean isHaveNone() {
        return havePieces.isEmpty();
    }

    public boolean isVerified() {
        return getVerified().get();
    }

    /**
     * 当向某个节点请求了某个分片的某个分块 本地记录
     */
    public void onRequestPeerBlock(Peer peer, int pieceIndex, int blockIndex) {
        Map<Integer, Set<Integer>> requestingPieceBlock = peer2RequestingPieceBlocks.computeIfAbsent(peer.getIpPort(), (v) -> new HashMap<>());
        Set<Integer> orDefault = requestingPieceBlock.computeIfAbsent(pieceIndex, (v) -> new HashSet<>());
        orDefault.add(blockIndex);
    }

    /**
     * 当从某个peer返回了某个piece的某个block
     */
    public void onResponsePeerBlock(Peer peer, int pieceIndex, int blockIndex) {
        Map<Integer, Set<Integer>> requestingPieceBlock = peer2RequestingPieceBlocks.computeIfAbsent(peer.getIpPort(), (v) -> new HashMap<>());
        Set<Integer> orDefault = requestingPieceBlock.computeIfAbsent(pieceIndex, (v) -> new HashSet<>());
        orDefault.remove(blockIndex);
    }

    /**
     * 当从某个peer返回了某个piece的某个block 的reject响应
     */
    public void onPeerBlockReject(Peer peer, int pieceIndex, int blockIndex) {
        Map<Integer, Set<Integer>> requestingPieceBlock = peer2RequestingPieceBlocks.computeIfAbsent(peer.getIpPort(), (v) -> new HashMap<>());
        Set<Integer> orDefault = requestingPieceBlock.computeIfAbsent(pieceIndex, (v) -> new HashSet<>());
        orDefault.remove(blockIndex);
        pieces.get(pieceIndex).setBlockNotRequest(blockIndex);
    }

    /**
     * 当某个peer不下载某个piece block
     */
    public void onPeerBlockRemove(Peer peer, int pieceIndex, int blockIndex) {
        this.onPeerBlockReject(peer, pieceIndex, blockIndex);
    }


    /**
     * 获取几个 piece  请求分片数组 <br>
     * 内部维护缺少哪些piece 没有则返回空数组，表示已经全部获取
     * TODO 待优化
     *
     * @param peer 当前需要获取的 peer
     */
    public List<TorrentRequestMessage> getRequestPieceMessages(Peer peer) {
        List<TorrentRequestMessage> bufList = new ArrayList<>();
        // 判断元数据是否初始化
        if (this.getMetadataInfo() == null) {
            return bufList;
        }
        if (!this.verified.get()) {
            return bufList;
        }
        if (task.isPaused() || task.isStopped()) {
            return bufList;
        }
        // 考虑Fast Allow,（因为unchoke 数量不多，很多peer都是给fast allow保持连接试探）
        // 判断是否被阻塞 和没有快速允许的
        if (peer.getPeerSessionInfo().getIsChoked() && !peer.haveFastAllow()) {
            return bufList;
        }
        if (peer.getRestPieceBlockRequestCount() <= 0) {
            return bufList;
        }

        //下载首先是选择正在下载中的并且当前peer存在的
        //没有则获取新的piece下载（通过挑选算法


        //获取正在下载的分片
        List<Piece> list = new ArrayList<>(pieces.values().stream()
                .filter(v -> !v.isComplete())
                .filter(Piece::isDownloading)
                .filter(v -> peer.canRequestPiece(v.getIndex()))
                .toList());
        int index = 0;
        while (true) {
            //当前节点剩余可下载的分块
            if (peer.getRestPieceBlockRequestCount() <= 0) {
                break;
            }

            //获取分片
            Piece piece;
            if (index >= list.size()) {
                //如果大于list长度。则尝试下载新的piece节点
                // 控制最大同时下载的piece数量
                piece = this.findNewPiece(peer);

                if (piece == null) {
                    //没有可下载的piece了（至少对于该peer来说
                    break;
                }
                piece.setIsDownloading();
                task.emitEvent(new TorrentPieceDownloadingEvent(task, piece.getIndex()));
            } else {
                piece = list.get(index++);
            }
            //该节点没有该分片
            if (!peer.havePiece(piece.getIndex())) {
                continue;
            }
            //获取分片的下一个块
            while (true) {
                //该节点没有同时下载的并发数量了
                if (peer.getRestPieceBlockRequestCount() <= 0) {
                    break;
                }
                //获取分片的下一个块
                //TODO 最后阶段允许多个peer下载同一个分块（加速下载）
                synchronized (piece) {
                    Integer nextDownloadBlockIndex = piece.getNextDownloadBlockIndex(peer);
                    if (nextDownloadBlockIndex == null) break;
                    peer.onRequestPieceBlock(piece.getIndex(), nextDownloadBlockIndex);
//                    log.debug("请求peer:{}分块: pieceIndex: {}, blockIndex: {}", peer.getIp(), piece.getIndex(), nextDownloadBlockIndex);
//                    bufList.add(PeerMessageEncode.createRequestPieceMessage(piece.getIndex(), nextDownloadBlockIndex, peer.getMetadataInfo().getTotalLength(), peer.getMetadataInfo().getPieceLength()));
                    bufList.add(new TorrentRequestMessage(peer, piece.getIndex(), nextDownloadBlockIndex, peer.getMetadataInfo().getTotalLength(), peer.getMetadataInfo().getPieceLength()));
                }
            }
        }
        bufList.forEach(v -> this.onRequestPeerBlock(peer, v.getPieceIndex(), v.getBlockIndex()));
        return bufList;
    }


    /**
     * 寻找下一个新的需要下载的piece
     * 优先级	策略	目的
     * 最高	「进度优先（End Game）」	下载已完成 80%+ 的 Piece（仅剩少量 Block），快速凑齐完整 Piece；
     * 次高	「稀缺优先（Rarest First）」	优先下载网络中副本最少的 Piece，避免因某个 Piece 稀缺导致最终卡壳；
     * 保底	「随机补充」	若所有 Piece 稀缺度相近，随机选少量 Piece 避免过度聚焦；
     *
     * @param peer 节点
     */
    private Piece findNewPiece(Peer peer) {
        //获取没有正在下载的piece
        List<Piece> list = new ArrayList<>(pieces.values().stream()
                //未在下载中
                .filter(v -> !v.isDownloading())
                //未完成
                .filter(v -> !v.isComplete())
                //当前peer能够下载该peer
                .filter(v -> peer.canRequestPiece(v.getIndex()))
                .toList());

        //按照piece稀有程度
        list.sort(Comparator.comparingInt(a -> a.getPeersHaveAmount().intValue()));
        //通过优先级（逆序）和稀有程度排序（正序
        list.sort((a, b) -> {
            int i = b.getPriority().value - a.getPriority().value;
            if (i == 0) {
                return a.getPeersHaveAmount().intValue() - b.getPeersHaveAmount().intValue();
            }
            return i;
        });

        if (!list.isEmpty()) {

            //log.info("找到新的piece:{}", piece.getIndex());
            return list.get(0);
        }
        return null;


    }


    /**
     * 上传pieceData
     *
     * @param peer        当前peer
     * @param pieceIndex  pieceIndex
     * @param blockOffset 块的偏移
     * @param blockLength 块的长度
     */
    public void uploadPieceBlockData(Peer peer, int pieceIndex, int blockOffset, int blockLength) {
//        uploadThreadPool.submit(() -> {
        if (!peer.isConnecting()) {
            return;
        }
        try {
            byte[] bytes = pieceCache.get(pieceIndex);
            byte[] blockData = Arrays.copyOfRange(bytes, blockOffset, blockOffset + blockLength);
            peer.writeAndFlush(new TorrentPieceMessage(peer, pieceIndex, blockOffset, blockData));
            peer.addUploaded(blockData.length);
            this.uploadedLength.addAndGet(blockLength);
            getTask().emitUploadData(blockLength);
        } catch (Exception e) {
            Piece piece = peer.getTask().getPieceManager().getPiece(pieceIndex);
            log.error("torrent:{},{}获取piece:{},{}失败:", getMetadataInfo().getName(), peer.getIpPort(), pieceIndex, piece.isStore(), e);
        }


//        });

    }

    /**
     * @param pieceIndex pieceIndex
     * @param priority   优先级
     */
    public void piecePriority(int pieceIndex, PiecePriority priority) {
        Piece piece = pieces.get(pieceIndex);
        piece.setPriority(priority);
    }

    public long getMemoryBlockCacheBytes() {
        return pieces.values().stream()
                .filter(Piece::isDownloading)
                .filter(v -> !v.isComplete())
                .mapToLong(Piece::blockCacheBytes)
                .sum();

    }

    public List<Integer> getDownloadingPieces() {
        return pieces.values().stream()
                .filter(Piece::isDownloading)
                .map(Piece::getIndex)
                .toList();
    }

    public List<Integer> getDownloadDonePieces() {
        return pieces.values().stream()
                .filter(Piece::isComplete)
                .map(Piece::getIndex)
                .toList();
    }

    public double getDownloadingPercent(int pieceIndex) {
        Piece piece = pieces.get(pieceIndex);
        return piece.getCompletedRate();
    }

    /**
     * 保存断点数据
     */
    public void saveResumeData() {
        // 10s 内没有保存过断点数据，才保存
        if (lastResumeTime.get() + 30_000 > System.currentTimeMillis()) {
            return;
        }
        fileOperationSingleThreadPool.submit(this::saveResumeDataNow);
    }

    public void saveResumeDataNow() {
        lastResumeTime.set(System.currentTimeMillis());
        TorrentResumeData torrentResumeData = new TorrentResumeData();
        torrentResumeData.setInfoHash(getInfoHashBytes());
        torrentResumeData.setTotalUpload(task.getUpload());

        List<Integer> completedPieces = pieces.values().stream().filter(Piece::isStore).map(Piece::getIndex).toList();
        torrentResumeData.setCompletedPieces(completedPieces);

        Map<Integer, Map<Integer, byte[]>> downloadingPieces = Maps.newHashMap();


        pieces.values().stream()
                .filter(Piece::isDownloading)
                .forEach(piece -> {
                    HashMap<Integer, byte[]> value = Maps.newHashMap();
                    Map<Integer, byte[]> blockDataMap = piece.getBlockDataMap();
                    if (blockDataMap == null) {
                        return;
                    }
                    value.putAll(blockDataMap);
                    downloadingPieces.put(piece.getIndex(), value);
                });

        torrentResumeData.setDownloadingPieces(downloadingPieces);
        torrentResumeData.setActivePeers(task.getTaskPeersManager().getActivePeers().stream().map(PeerInfo::new).toList());

        try {
            File resumeDataFile = task.getResumeFile();
            Files.write(resumeDataFile.toPath(), torrentResumeData.toData());
            getTask().emitEvent(new TorrentSaveResumeDataEvent(task));
        } catch (Exception e) {
            log.error("保存断点数据失败:", e);
        }
    }

    /**
     *
     * 返回完成字节数
     *
     * @param beginOfTorrent 开始index
     * @param endOfTorrent   结束index
     */
    public Long getDownloadBytes(long beginOfTorrent, long endOfTorrent) {
        MetadataInfo metadataInfo = getMetadataInfo();
        if (metadataInfo == null) {
            return 0L;
        }
        return pieces.values().stream()
                .filter(Piece::isComplete)
                .filter(v -> {
                    long pieceStart = (long) v.getIndex() * metadataInfo.getPieceLength();
                    long pieceEnd = pieceStart + metadataInfo.getPieceLength();
                    return (pieceStart >= beginOfTorrent && pieceStart <= endOfTorrent) || (pieceEnd >= beginOfTorrent && pieceEnd <= endOfTorrent);
                })
                .mapToLong(v -> {
                    long pieceStart = (long) v.getIndex() * metadataInfo.getPieceLength();
                    long pieceEnd = pieceStart + metadataInfo.getPieceLength();
                    if ((pieceStart >= beginOfTorrent && pieceStart <= endOfTorrent) && (pieceEnd >= beginOfTorrent && pieceEnd <= endOfTorrent)) {
                        return v.getLength();
                    } else if (pieceStart >= beginOfTorrent && pieceStart <= endOfTorrent) {
                        return pieceEnd - beginOfTorrent;
                    } else if (pieceEnd >= beginOfTorrent && pieceEnd <= endOfTorrent) {
                        return endOfTorrent - pieceStart;
                    } else {
                        return 0;
                    }
                })
                .sum();
    }

    public long getLeft() {
        MetadataInfo metadataInfo = getMetadataInfo();
        if (metadataInfo == null) {
            return 0L;
        }
        return pieces.values().stream()
                .filter(v -> !v.isComplete())
                .mapToLong(Piece::getLength)
                .sum();
    }

    /**
     * 获取需要下载的分片数量
     */
    public int getNeedDownloadPieceCount() {
        return Math.toIntExact(pieces.values().stream().filter(v -> v.getPriority() != PiecePriority.IGNORE).count());
    }

    public void pushPieceToWaitWritten(Integer pieceIndex) {
        try {
            Piece piece = pieces.get(pieceIndex);
            piece.setIsDownloadDone();
            this.waitFlushPieces.put(piece);
        } catch (Exception e) {
            log.error("pushPieceToWaitWritten error: {}", e.getMessage(), e);
        }
    }
}
