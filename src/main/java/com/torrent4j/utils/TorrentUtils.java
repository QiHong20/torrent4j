package com.torrent4j.utils;

import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.TorrentFile;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class TorrentUtils {

    public static boolean verify(List<byte[]> metadataBytes, String infoHash) {
        try {
            // 3. 计算 metadata 字节数组的 SHA-1 哈希（核心步骤）
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            for (byte[] bytes : metadataBytes) {
                sha1.update(bytes);
            }
            byte[] actualHash = sha1.digest(); // 计算实际哈希（20 字节二进制）

            // 4. 将 16 进制 info_hash 字符串转为 20 字节二进制数组（目标哈希）
            byte[] targetHash = ByteUtils.hex2Bytes(infoHash);

            // 5. 字节级对比：实际哈希 vs 目标哈希（完全一致才合法）
            return Arrays.equals(actualHash, targetHash);

        } catch (NoSuchAlgorithmException e) {
            // SHA-1 是 JDK 内置算法，理论上不会抛出此异常，兜底处理
            throw new RuntimeException("SHA-1 哈希算法不可用", e);
        }
    }

    public static byte[] getInfoHash(byte[] metadataBytes) {
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            sha1.update(metadataBytes);
            return sha1.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-1 哈希算法不可用", e);
        }
    }

    /**
     * 获取piece数据
     */
    public static byte[] getPieceData(MetadataInfo metadataInfo, File savePath, int pieceIndex) {
        List<TorrentFile> files = metadataInfo.getFiles();
        // 空 Piece 防御
        if (pieceIndex < 0) {
            return null;
        }
        int pieceLength = metadataInfo.getPieceLength();
        long totalLength = metadataInfo.getTotalLength();
        long pieceAbsStart = (long) pieceIndex * pieceLength;
        long pieceAbsEnd = Math.min(pieceAbsStart + pieceLength, totalLength);
        int pieceActualLen = (int) (pieceAbsEnd - pieceAbsStart); // 实际长度（最后一个 Piece 可能更短）

        // 2. 初始化缓冲区存储 Piece 数据
        ByteBuffer pieceBuffer = ByteBuffer.allocate(pieceActualLen);
        for (TorrentFile file : files) {
            //文件开始的位置
            long fileAbsStart = file.getBeginOfTorrent();
            //文件结束的位置
            long fileAbsEnd = file.getEndOfTorrent();

            //与当前 Piece 无重叠
            if (fileAbsEnd <= pieceAbsStart || fileAbsStart >= pieceAbsEnd) {
                continue;
            }

            File fullFile = file.getFullPath(savePath, metadataInfo.getName());
            // 跳过：文件不存在 或
            if (!fullFile.exists()) {
                return null;
            }
            try {
                // 4. 计算文件内需要读取的片段范围
                // 重叠区域在文件内的起始偏移（相对于文件本身）
                long readOffsetInFile = Math.max(pieceAbsStart, fileAbsStart) - fileAbsStart;
                // 重叠区域的结束偏移（相对于文件本身）
                long readEndInFile = Math.min(pieceAbsEnd, fileAbsEnd) - fileAbsStart;
                // 本次读取的字节长度
                int readLen = (int) (readEndInFile - readOffsetInFile);

                // 5. 读取文件指定片段
                byte[] fileSegment = readFileBytes(file, fullFile, readOffsetInFile, readLen);
                if (fileSegment != null) {
                    pieceBuffer.put(fileSegment); // 写入 Piece 缓冲区
                }

                // 提前终止：Piece 数据已读取完整
                if (pieceBuffer.position() >= pieceActualLen) {
                    break;
                }
            } catch (Exception e) {
                log.error("error is", e);
                return null;
            }

        }
        return pieceBuffer.array();

    }

    /**
     * 读取文件指定偏移的字节片段
     *
     * @param torrentFile
     * @param file        目标文件
     * @param offset      文件内起始偏移
     * @param length      读取长度
     * @return 读取的字节数组，失败返回 null
     */
    private static byte[] readFileBytes(TorrentFile torrentFile, File file, long offset, int length) {
        if (length <= 0) {
            return null;
        }
        if (torrentFile.getRaf() != null) {
            RandomAccessFile raf = torrentFile.getRaf();
            try {
                // 校验文件长度是否足够
                if (offset + length > raf.length()) {
                    return null;
                }
                raf.seek(offset);
                byte[] buffer = new byte[length];
                raf.readFully(buffer); // 确保读取指定长度（不足则抛 EOFException）
                return buffer;
            } catch (Exception e) {
                log.error("error is", e);
                throw new RuntimeException(e);
            }
        } else {
            try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                // 校验文件长度是否足够
                if (offset + length > raf.length()) {
                    return null;
                }
                raf.seek(offset);
                byte[] buffer = new byte[length];
                raf.readFully(buffer); // 确保读取指定长度（不足则抛 EOFException）
                return buffer;
            } catch (Exception e) {
                log.error("error is", e);
                throw new RuntimeException(e);

            }
        }


    }


    @Data
    public static class FileVerifyResult {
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
        private AtomicInteger downloadedPieces;

    }

    @Data
    public static class VerifyUnit {
        private byte[] data;
        /**
         * -1则表示没有了
         */
        private Integer pieceIndex;

    }

    public static FileVerifyResult verifyFile(File savePath, MetadataInfo metadataInfo) {
        try {


            int pieceLength = metadataInfo.getPieceLength();
            int threadSize = 50 / (pieceLength / 1024 / 1024);

            long start = System.currentTimeMillis();
            CountDownLatch countDownLatch = new CountDownLatch(threadSize + 1);

            LinkedBlockingQueue<VerifyUnit> waitVerifyPiece = new LinkedBlockingQueue<>(threadSize * 2);

            //存在数据的piece 线程安全
            LinkedBlockingQueue<Integer> haveDataPiece = new LinkedBlockingQueue<>();


            ExecutorService executorService = Executors.newFixedThreadPool(threadSize);

            for (int i = 0; i < threadSize + 1; i++) {
                if (i == 0) {
                    //生产者
                    executorService.submit(() -> {
                        try {
                            int pieceIndex = 0;
                            byte[] restBytes = null;
                            for (TorrentFile file : metadataInfo.getFiles()) {
                                //当前文件的pieceIndex

                                pieceIndex = restBytes == null ? Math.toIntExact(file.getBeginOfTorrent() / pieceLength) : pieceIndex;
                                File fileFullPath = file.getFullPath(savePath, metadataInfo.getName());
                                if (!fileFullPath.exists()) {
                                    restBytes = null;
                                    continue;
                                }
                                try (FileInputStream fis = new FileInputStream(fileFullPath)) {
                                    while (true) {
                                        //说明有残留的
                                        if (restBytes != null) {
                                            int restLength = restBytes.length;
                                            byte[] fileData = new byte[pieceLength - restLength];
                                            int read = fis.read(fileData);
                                            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                                            byteArrayOutputStream.write(restBytes);
                                            byteArrayOutputStream.write(Arrays.copyOf(fileData, read));
                                            byte[] byteArray = byteArrayOutputStream.toByteArray();
                                            if (restLength + read < pieceLength) {
                                                // 添加下一个文件的
                                                restBytes = byteArray;
                                                break;
                                            } else {

                                                VerifyUnit verifyUnit = new VerifyUnit();
                                                verifyUnit.setData(byteArray);
                                                verifyUnit.setPieceIndex(pieceIndex);
                                                waitVerifyPiece.put(verifyUnit);
                                                pieceIndex++;

                                                restBytes = null;
                                                continue;
                                            }
                                        }

                                        byte[] fileData = new byte[pieceLength];
                                        int read = fis.read(fileData);
                                        if (read < pieceLength) {
                                            // 添加下一个文件的
                                            restBytes = Arrays.copyOf(fileData, read);
                                            break;
                                        }

                                        VerifyUnit verifyUnit = new VerifyUnit();
                                        verifyUnit.setData(fileData);
                                        verifyUnit.setPieceIndex(pieceIndex);
                                        waitVerifyPiece.put(verifyUnit);
                                        pieceIndex++;


                                    }
                                }
                            }
                            if (restBytes != null) {
                                VerifyUnit verifyUnit = new VerifyUnit();
                                verifyUnit.setData(restBytes);
                                verifyUnit.setPieceIndex(pieceIndex);
                                waitVerifyPiece.put(verifyUnit);
                            }
                            VerifyUnit verifyUnit = new VerifyUnit();
                            verifyUnit.setPieceIndex(-1);
                            waitVerifyPiece.put(verifyUnit);
                        } catch (Exception e) {
                            log.error("error is ", e);
                        }
                        countDownLatch.countDown();

                    });
                } else {
                    //处理线程
                    executorService.submit(() -> {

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
//                                log.debug("正在校验piece:{}的数据", verifyUnit.getPieceIndex());

                                if (Arrays.equals(sha1.digest(verifyUnit.getData()), metadataInfo.getPieceSha1(verifyUnit.getPieceIndex()))) {
                                    haveDataPiece.put(verifyUnit.getPieceIndex());
                                }

                            }
                        } catch (Exception e) {
                            log.error("eeror is ", e);
                        }
                    });

                }
            }

            //等待
            countDownLatch.await(5, TimeUnit.MINUTES);
            long end=System.currentTimeMillis();
            log.info("校验结束,花费时间:{}秒", (end-start)/1000);

            List<Integer> haveDataPieceList = new ArrayList<>();
            haveDataPiece.drainTo(haveDataPieceList, Integer.MAX_VALUE);

            log.info("校验成功的piece有{}/{}个，downloaded：{}", haveDataPieceList.size(), metadataInfo.getPieceCount(), haveDataPieceList.size());
            FileVerifyResult result = new FileVerifyResult();
            BitSet havePieces = new BitSet(metadataInfo.getPieceCount());
            result.setDownloadedPieces(new AtomicInteger(haveDataPieceList.size()));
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
}
