package com.torrent4j.utils;

import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.TorrentFile;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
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

                                pieceIndex = restBytes == null ? Math.toIntExact(file.getBegin() / pieceLength) : pieceIndex;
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
            log.info("校验结束");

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
            return null;
        }

    }
}
