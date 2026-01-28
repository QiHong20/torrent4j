package com.torrent4j.utils;

import com.torrent4j.enums.PiecePriority;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.model.*;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

@Slf4j
public class TorrentVerifyUtils {

    @FunctionalInterface
    public interface VerifyNotifier {
        void notifyVerifyResult(double progress);
    }

    @FunctionalInterface
    public interface VerifyPieceNotifier {
        void notifyVerifyPiece(Integer pieceIndex);
    }

    public static FileVerifyResult verifyFile(
            PieceManager pieceManager,
                                              Map<Integer, Piece> pieceMap,
                                              MetadataInfo metadataInfo,
                                              Function<Integer, byte[]> getPieceCache,
                                              VerifyNotifier verifyNotifier,
                                              VerifyPieceNotifier verifyPieceNotifier) {
        File savePath = pieceManager.getSavePath();
        try {
            int pieceLength = metadataInfo.getPieceLength();
//            int threadSize = pieceLength / 1024 / 20;
            int threadSize = 5;
//            int threadSize = 2;

            long start = System.currentTimeMillis();
            CountDownLatch countDownLatch = new CountDownLatch(threadSize);

            LinkedBlockingQueue<VerifyUnit> waitVerifyPiece = new LinkedBlockingQueue<>(threadSize * 2);

            //存在数据的piece 线程安全
            LinkedBlockingQueue<Integer> haveDataPiece = new LinkedBlockingQueue<>();


            ExecutorService executorService = Executors.newFixedThreadPool(threadSize + 1);

            AtomicInteger verifyCount = new AtomicInteger(0);
            for (int i = 0; i < threadSize + 1; i++) {
                if (i == 0) {
                    //单一生产者
                    executorService.submit(() -> {
                        produceVerUnit(savePath, pieceMap, metadataInfo, pieceLength, waitVerifyPiece, getPieceCache, pieceManager);
                    });
                } else {
                    //多消费者
                    executorService.submit(() -> {
                        verifyUnit(metadataInfo, waitVerifyPiece, countDownLatch, haveDataPiece, verifyCount, verifyNotifier, verifyPieceNotifier);
                    });

                }
            }

            log.debug("等待校验文件完成:{}", metadataInfo.getName());
            //等待
            countDownLatch.await(5, TimeUnit.MINUTES);
            long end = System.currentTimeMillis();
            log.debug("校验结束,花费时间:{}秒", (end - start) / 1000);

            List<Integer> haveDataPieceList = new ArrayList<>();
            haveDataPiece.drainTo(haveDataPieceList, Integer.MAX_VALUE);

            log.debug("校验成功的piece有{}/{}个，downloaded：{}", haveDataPieceList.size(), metadataInfo.getPieceCount(), haveDataPieceList.size());
            FileVerifyResult result = new FileVerifyResult();
            BitSet havePieces = new BitSet(metadataInfo.getPieceCount());
            for (Integer i : haveDataPieceList) {
                havePieces.set(i);
            }

            result.setHavePieces(havePieces);
            return result;
        } catch (Exception e) {
            log.error("error is ", e);
            throw new RuntimeException(e);
        }

    }

    private static void verifyUnit(MetadataInfo metadataInfo,
                                   LinkedBlockingQueue<VerifyUnit> waitVerifyPiece,
                                   CountDownLatch countDownLatch,
                                   LinkedBlockingQueue<Integer> haveDataPiece,
                                   AtomicInteger verifyCount,
                                   VerifyNotifier verifyNotifier,
                                   VerifyPieceNotifier verifyPieceNotifier
    ) {
        try {

            while (true) {
                MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
                VerifyUnit verifyUnit = waitVerifyPiece.take();
                //终止
                if (verifyUnit.getPieceIndex() == -1) {
                    countDownLatch.countDown();
                    //放回去，其他的也终止
                    waitVerifyPiece.put(verifyUnit);
                    break;
                }

                if (Arrays.equals(sha1.digest(verifyUnit.getData()), metadataInfo.getPieceSha1(verifyUnit.getPieceIndex()))) {
                    haveDataPiece.put(verifyUnit.getPieceIndex());
                    verifyPieceNotifier.notifyVerifyPiece(verifyUnit.getPieceIndex());
                }
                if (verifyNotifier != null) {
                    //通知校验进度
                    verifyNotifier.notifyVerifyResult((double) verifyCount.addAndGet(1) / metadataInfo.getPieceCount());
                }

            }
        } catch (Exception e) {
            log.error("error is ", e);
        }
    }

    /**
     * 生产piece数据，没有则产生pieceIndex=-1的终止数据
     */
    private static void produceVerUnit(File savePath,
                                       Map<Integer, Piece> pieceMap,
                                       MetadataInfo metadataInfo,
                                       int pieceLength,
                                       LinkedBlockingQueue<VerifyUnit> waitVerifyPiece,
                                       Function<Integer, byte[]> getPieceCache, PieceManager pieceManager) {
        Map<Integer, RandomAccessFile> fileMap = new HashMap<>();
        try {
            Set<Integer> notExistFile = new HashSet<>();


            for (int pieceIndex = 0; pieceIndex < metadataInfo.getPieceCount(); pieceIndex++) {
                Piece piece = pieceMap.get(pieceIndex);
                if (piece.getPriority() == PiecePriority.IGNORE) {
                    continue;
                }
                long pieceStartOfTorrent = (long) pieceIndex * (long) pieceLength;
                long pieceEndOfTorrent = Math.min(pieceStartOfTorrent + pieceLength, metadataInfo.getTotalLength());

                List<TorrentFile> list = metadataInfo.getFiles().stream().filter(file -> {
                    long fileBeginOfTorrent = file.getBeginOfTorrent();
                    long fileEndOfTorrent = file.getEndOfTorrent();
                    return pieceStartOfTorrent <= fileEndOfTorrent && pieceEndOfTorrent >= fileBeginOfTorrent;
                }).toList();
                ByteArrayOutputStream bos = new ByteArrayOutputStream(metadataInfo.getPieceLength());
                boolean isFail = false;
                for (TorrentFile torrentFile : list) {
                    if (notExistFile.contains(torrentFile.getIndex())) {
                        isFail = true;
                        break;
                    }
                    File fullPath = torrentFile.getFullPath(savePath, metadataInfo.getName());
                    if (!fullPath.exists()) {
                        notExistFile.add(torrentFile.getIndex());
                        isFail = true;
                        break;
                    }
                    RandomAccessFile randomAccessFile = fileMap.computeIfAbsent(torrentFile.getIndex(), k -> {
                        try {
                            return new RandomAccessFile(fullPath, "r");
                        } catch (FileNotFoundException e) {
                            log.error("error is ", e);
                            throw new RuntimeException(e);
                        }
                    });
                    long fileBeginOfTorrent = torrentFile.getBeginOfTorrent();
                    long fileEndOfTorrent = torrentFile.getEndOfTorrent();
                    long seek = Math.max(pieceStartOfTorrent - fileBeginOfTorrent, 0);
                    randomAccessFile.seek(seek);
                    byte[] data = new byte[pieceLength - bos.size()];
                    int read = randomAccessFile.read(data);
                    if (read > 0) {
                        bos.write(data, 0, read);
                    }
                }
                if (!isFail) {
                    waitVerifyPiece.put(new VerifyUnit(bos.toByteArray(), pieceIndex));
//                    log.debug("push 第{}/{}个校验单元,当前积累：{}个", pieceIndex, metadataInfo.getPieceCount(), waitVerifyPiece.size());
                } else {
                    byte[] data = getPieceCache.apply(pieceIndex);

                    if (data != null) {
                        waitVerifyPiece.put(new VerifyUnit(data, pieceIndex));
                        piece.setData(data);
                        pieceManager.pushPieceToWaitWritten(pieceIndex);
                    }
                }
            }

            //获取缓存中的数据

            VerifyUnit verifyUnit = new VerifyUnit();
            verifyUnit.setPieceIndex(-1);
            waitVerifyPiece.put(verifyUnit);
//            log.debug("push 第{}/{}个校验单元", verifyUnit.getPieceIndex(), metadataInfo.getPieceCount());

        } catch (Exception e) {
            log.error("error is ", e);
            throw new RuntimeException(e);
        } finally {
            fileMap.values().forEach(v -> {

                try {
                    v.close();
                } catch (IOException e) {
                    log.error("error is ", e);
                    throw new RuntimeException(e);
                }

            });
        }
    }

}
