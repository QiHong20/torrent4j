package com.torrent4j.utils;

import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.TorrentFile;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class TorrentUtils {

    public static final byte[] PLAIN_HANDSHAKE = new byte[]{
            (byte) 0x13, 'B', 'i', 't', 'T', 'o', 'r', 'r', 'e', 'n', 't', ' ', 'p', 'r', 'o', 't', 'o', 'c', 'o', 'l'
    };

    public static String getMagnetInfoHash(String magnetUrl) {
        if (magnetUrl == null || magnetUrl.isEmpty()) {
            throw new RuntimeException("magnetUrl is null");
        }
        if (Objects.equals(magnetUrl.length(), 40)) {
            return magnetUrl;
        }
        return magnetUrl.substring(magnetUrl.indexOf("btih:") + 5, magnetUrl.indexOf("btih:") + 45).toUpperCase();
    }

    public static boolean isPlainHandshake(byte[] bytes) {
        return Arrays.equals(Arrays.copyOfRange(bytes, 0, PLAIN_HANDSHAKE.length), PLAIN_HANDSHAKE);
    }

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

//    public static byte[] randomId() {
//        byte[] bytes = "-AZ2060-".getBytes();

    /// /        byte[] bytes = "-UT355S-".getBytes();
//        byte[] reset = new byte[20 - bytes.length];
//        new Random().nextBytes(reset);
//
//        return ByteUtils.concat(bytes, reset);
//
//    }
    public static byte[] randomId() {
        byte[] reset = new byte[20];
        new Random().nextBytes(reset);

        return reset;

    }

    public static int getBlockAmount(int pieceLength) {
        return (pieceLength) / (16 * 1024) + (pieceLength % (16 * 1024) == 0 ? 0 : 1);
    }

    public static BitSet getBitSet(byte[] bitfield, int pieceCount) {
        // 1. 入参合法性校验
        if (pieceCount < 0) {
            throw new IllegalArgumentException("总 Piece 数不能为负数: " + pieceCount);
        }
        if (pieceCount == 0) {
            return new BitSet(0); // 无 Piece 时返回空 BitSet
        }
        if (bitfield == null || bitfield.length == 0) {
            log.warn("Bitfield 字节数组为空，返回空 BitSet（表示无任何 Piece）");
            return new BitSet(pieceCount);
        }
        int index = 0;
        BitSet bitSet = new BitSet(pieceCount);

        for (byte bit : bitfield) {
            if ((bit & 0x80) != 0) {
                bitSet.set(index * 8);
            }
            if ((bit & 0x40) != 0) {
                bitSet.set(index * 8 + 1);
            }
            if ((bit & 0x20) != 0) {
                bitSet.set(index * 8 + 2);
            }
            if ((bit & 0x10) != 0) {
                bitSet.set(index * 8 + 3);
            }
            if ((bit & 0x08) != 0) {
                bitSet.set(index * 8 + 4);
            }
            if ((bit & 0x04) != 0) {
                bitSet.set(index * 8 + 5);
            }
            if ((bit & 0x02) != 0) {
                bitSet.set(index * 8 + 6);
            }
            if ((bit & 0x01) != 0) {
                bitSet.set(index * 8 + 7);
            }


            index++;
        }
        return bitSet;
    }

    public static List<Integer> getHavePieceList(BitSet havePieces) {

        List<Integer> objects = new ArrayList<>();

        for (int i = 0; i < havePieces.length(); i++) {
            if (havePieces.get(i)) {
                objects.add(i);
            }
        }

        return objects;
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

        public VerifyUnit(byte[] data, Integer pieceIndex) {
            this.data = data;
            this.pieceIndex = pieceIndex;
        }

        public VerifyUnit() {
        }
    }

    public static FileVerifyResult verifyFile(File savePath, MetadataInfo metadataInfo) {
        try {
            int pieceLength = metadataInfo.getPieceLength();
            int threadSize = pieceLength / 1024 / 20;
//            int threadSize = 1;

            long start = System.currentTimeMillis();
            CountDownLatch countDownLatch = new CountDownLatch(threadSize);

            LinkedBlockingQueue<VerifyUnit> waitVerifyPiece = new LinkedBlockingQueue<>(threadSize * 2);

            //存在数据的piece 线程安全
            LinkedBlockingQueue<Integer> haveDataPiece = new LinkedBlockingQueue<>();


            ExecutorService executorService = Executors.newFixedThreadPool(threadSize + 1);

            for (int i = 0; i < threadSize + 1; i++) {
                if (i == 0) {
                    //单一生产者
                    executorService.submit(() -> {
                        produceVerUnit(savePath, metadataInfo, pieceLength, waitVerifyPiece, countDownLatch);

                    });
                } else {
                    //多消费者
                    executorService.submit(() -> {
                        verifyUnit(metadataInfo, waitVerifyPiece, countDownLatch, haveDataPiece);
                    });

                }
            }

            log.info("等待校验文件完成:{}", metadataInfo.getName());
            //等待
            countDownLatch.await(5, TimeUnit.MINUTES);
            long end = System.currentTimeMillis();
            log.info("校验结束,花费时间:{}秒", (end - start) / 1000);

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

    private static void verifyUnit(MetadataInfo metadataInfo, LinkedBlockingQueue<VerifyUnit> waitVerifyPiece, CountDownLatch countDownLatch, LinkedBlockingQueue<Integer> haveDataPiece) {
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
                } else {
//                    log.warn("piece:{}校验失败", verifyUnit.getPieceIndex());
                }

            }
        } catch (Exception e) {
            log.error("eeror is ", e);
        }
    }

    /**
     * 生产piece数据，没有则产生pieceIndex=-1的终止数据
     */
    private static void produceVerUnit(File savePath, MetadataInfo metadataInfo, int pieceLength, LinkedBlockingQueue<VerifyUnit> waitVerifyPiece, CountDownLatch countDownLatch) {
        Map<Integer, RandomAccessFile> fileMap = new HashMap<>();
        try {
            Set<Integer> notExistFile = new HashSet<>();


            for (int pieceIndex = 0; pieceIndex < metadataInfo.getPieceCount(); pieceIndex++) {
                long pieceStartOfTorrent = (long) pieceIndex * (long) pieceLength;
                long pieceEndOfTorrent = Math.min(pieceStartOfTorrent + pieceLength, metadataInfo.getTotalLength());

                List<TorrentFile> list = metadataInfo.getFiles().stream().filter(file -> {
                    long fileBeginOfTorrent = file.getBeginOfTorrent();
                    long fileEndOfTorrent = file.getEndOfTorrent();
                    return pieceStartOfTorrent <= fileEndOfTorrent && pieceEndOfTorrent >= fileBeginOfTorrent;
                }).toList();
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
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
                    bos.write(data, 0, read);
                }
                if (!isFail) {
                    waitVerifyPiece.put(new VerifyUnit(bos.toByteArray(), pieceIndex));
                }


            }


            VerifyUnit verifyUnit = new VerifyUnit();
            verifyUnit.setPieceIndex(-1);
            waitVerifyPiece.put(verifyUnit);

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

    /**
     * 计算单个 Piece 的实际长度（处理最后一个 Piece 小于定义长度的情况）
     */
    public static int calculatePieceActualLength(int pieceIndex, int pieceLength, long totalLength) {
        long totalPieces = (totalLength + pieceLength - 1) / pieceLength;
        // 最后一个 Piece：总长度 - 前面所有 Piece 的总长度
        if (pieceIndex == totalPieces - 1) {
            return Math.toIntExact(totalLength - (long) pieceIndex * pieceLength);
        }
        // 非最后一个 Piece：使用定义的 Piece 长度
        return pieceLength;
    }

    /**
     * 计算单个 Block 的长度（最后一个 Block 可能小于 16KB）
     */
    public static int calculateBlockLength(int blockBeginOffset, int defaultBlockSize, long pieceActualLength) {
        // 剩余未请求的字节数
        long remainingBytes = pieceActualLength - blockBeginOffset;
        // 剩余字节 < 默认 Block 大小 → 取剩余字节数，否则取默认大小
        return remainingBytes < defaultBlockSize ? (int) remainingBytes : defaultBlockSize;
    }

}
