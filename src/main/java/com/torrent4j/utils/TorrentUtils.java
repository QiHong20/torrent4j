package com.torrent4j.utils;

import com.torrent4j.model.FileVerifyResult;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.TorrentFile;
import com.torrent4j.model.VerifyUnit;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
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

    public static List<NetUtils.IpPort> parsePeers(byte[] peers) {
        List<NetUtils.IpPort> ipPorts = new ArrayList<>();
        for (int i = 0; i < peers.length; i += 6) {
            byte[] ipBytes = Arrays.copyOfRange(peers, i, i + 4);
            byte[] portBytes = Arrays.copyOfRange(peers, i + 4, i + 6);
            ipPorts.add(new NetUtils.IpPort(NetUtils.convertIp(ipBytes), NetUtils.convertPort(portBytes)));
        }
        return ipPorts;
    }

    public static List<NetUtils.IpPort> parsePeers6(byte[] peers) {
        List<NetUtils.IpPort> ipPorts = new ArrayList<>();
        for (int i = 0; i < peers.length; i += 18) {
            byte[] ipBytes = Arrays.copyOfRange(peers, i, i + 16);
            byte[] portBytes = Arrays.copyOfRange(peers, i + 16, i + 18);
            ipPorts.add(new NetUtils.IpPort(NetUtils.convertIp(ipBytes), NetUtils.convertPort(portBytes)));
        }
        return ipPorts;
    }

    public static String getMagnetInfoHash(String magnetUrl) {
        if (magnetUrl == null || magnetUrl.isEmpty()) {
            throw new RuntimeException("magnetUrl is null");
        }
        if (Objects.equals(magnetUrl.length(), 40)) {
            return magnetUrl;
        }
        return magnetUrl.substring(magnetUrl.indexOf("btih:") + 5, magnetUrl.indexOf("btih:") + 45).toLowerCase();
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

    @FunctionalInterface
    public interface VerifyNotifier {
        void notifyVerifyResult(double progress);
    }

    public static FileVerifyResult verifyFile(File savePath, MetadataInfo metadataInfo, VerifyNotifier verifyNotifier) {
        try {
            int pieceLength = metadataInfo.getPieceLength();
//            int threadSize = pieceLength / 1024 / 20;
            int threadSize = 4;
//            int threadSize = 1;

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
                        produceVerUnit(savePath, metadataInfo, pieceLength, waitVerifyPiece, countDownLatch);
                    });
                } else {
                    //多消费者
                    executorService.submit(() -> {
                        verifyUnit(metadataInfo, waitVerifyPiece, countDownLatch, haveDataPiece, verifyCount, verifyNotifier);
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
                                   VerifyNotifier verifyNotifier) {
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
                    if (read > 0) {
                        bos.write(data, 0, read);
                    }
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


    @Data
    public static class GenerateTorrent {
        private String name;

        private int pieceLength;

        private long totalLength;

        private List<byte[]> pieceSha1List;

        private List<GenerateTorrentFile> files;

        @Data
        public static class GenerateTorrentFile {

            private int index;
            private long length;
            private String path;

            private File file;
        }

        public byte[] toBytes() {

            Map<String, Object> objectObjectMap = new HashMap<>();

            Map<String, Object> info = new HashMap<>();
            info.put("name", name.getBytes(StandardCharsets.UTF_8));

            info.put("piece length", pieceLength);
            info.put("pieces", ByteUtils.concat(pieceSha1List));

            if (files.size() == 1) {
                info.put("length", files.get(0).getLength());
            } else {
                List<Map<String, Object>> fileList = new ArrayList<>();

                for (GenerateTorrentFile file : files) {
                    Map<String, Object> fileMap = new HashMap<>();
                    fileMap.put("length", file.getLength());
                    fileMap.put("path", Arrays.stream(file.getPath().split("/")).map(v -> v.getBytes(StandardCharsets.UTF_8)).toList());
                    fileList.add(fileMap);
                }
                info.put("files", fileList);
            }
            objectObjectMap.put("info", info);

            return BEncodeParser.encode(objectObjectMap);
        }
    }

    public static GenerateTorrent createMetadataInfo(File torrentSource) throws IOException {
        // 1. 入参合法性校验
        if (!torrentSource.exists()) {
            throw new FileNotFoundException("种子源文件/目录不存在: " + torrentSource.getAbsolutePath());
        }

        // 2. 初始化 MetadataInfo 核心参数
        GenerateTorrent metadataInfo = new GenerateTorrent();
        List<GenerateTorrent.GenerateTorrentFile> torrentFiles = new ArrayList<>();
        long totalFileLength = 0L;

        // 3. 区分处理：单个文件 / 目录（递归收集所有文件）
        String rootName = torrentSource.getName(); // 种子根名称（单个文件为文件名，目录为目录名）
        if (torrentSource.isFile()) {
            // 3.1 单个文件场景
            GenerateTorrent.GenerateTorrentFile singleFile = new GenerateTorrent.GenerateTorrentFile();
            singleFile.setIndex(0); // 单个文件索引为0
            singleFile.setLength(torrentSource.length());
            singleFile.setPath(torrentSource.getName()); // 文件路径段
            singleFile.setFile(torrentSource);
            torrentFiles.add(singleFile);
            totalFileLength = torrentSource.length();
            metadataInfo.setName(torrentSource.getName()); // 种子名称为文件名
        } else {
            // 3.2 目录场景：递归收集所有文件，按相对路径排序
            List<File> allFiles = listAllFilesRecursively(torrentSource);
            long currentOffset = 0L;
            int fileIndex = 0;
            for (File file : allFiles) {
                // 计算文件相对于根目录的路径段（比如 "dir1/file.txt" → ["dir1", "file.txt"]）
                String relativePath = getRelativePath(torrentSource, file);
//                List<String> pathSegments = Arrays.asList(relativePath.split(File.separator));

                GenerateTorrent.GenerateTorrentFile dirFile = new GenerateTorrent.GenerateTorrentFile();
                dirFile.setIndex(fileIndex++);
                dirFile.setLength(file.length());
                dirFile.setPath(relativePath);
                dirFile.setFile(file);

//                dirFile.setBeginOfTorrent(currentOffset); // 累计偏移
//                dirFile.setEndOfTorrent(currentOffset + file.length()); // 结束偏移
                torrentFiles.add(dirFile);

                totalFileLength += file.length();
//                currentOffset = dirFile.getEndOfTorrent();
            }
            metadataInfo.setName(rootName); // 种子名称为目录名
        }

        // 4. 设置核心元数据
        metadataInfo.setFiles(torrentFiles);
        metadataInfo.setTotalLength(totalFileLength);
        // 4.1 自动计算合理的分片长度（根据总大小适配，符合BT协议惯例）
        int pieceLength = calculateOptimalPieceLength(totalFileLength);
        metadataInfo.setPieceLength(pieceLength);
        log.info("种子元数据初始化完成：名称={}, 总大小={}MB, 分片长度={}KB, 文件数={}",
                metadataInfo.getName(),
                totalFileLength / 1024 / 1024.0,
                pieceLength / 1024,
                torrentFiles.size());

        // 5. 计算所有 Piece 的 SHA1 哈希（核心步骤）
        List<byte[]> pieceSha1s = calculatePieceHashes(metadataInfo);
        metadataInfo.setPieceSha1List(pieceSha1s); // 假设MetadataInfo有该字段存储分片哈希

        return metadataInfo;


    }

    /**
     * 计算所有 Piece 的 SHA1 哈希（按BT协议分块计算）
     */
    private static List<byte[]> calculatePieceHashes(GenerateTorrent metadataInfo) throws IOException {
        List<byte[]> pieceSha1s = new ArrayList<>();
        int pieceLength = metadataInfo.getPieceLength();
        long totalLength = metadataInfo.getTotalLength();
        long totalPieces = (totalLength + pieceLength - 1) / pieceLength; // 向上取整

        // 初始化分片缓冲区
        ByteBuffer pieceBuffer = ByteBuffer.allocate(pieceLength);
        MessageDigest sha1;
        try {
            sha1 = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-1算法不可用", e);
        }

        // 按文件列表读取数据，填充分片缓冲区
        List<GenerateTorrent.GenerateTorrentFile> torrentFiles = metadataInfo.getFiles();
        int currentPieceIndex = 0;
        long bytesProcessed = 0L;

        for (GenerateTorrent.GenerateTorrentFile torrentFile : torrentFiles) {
            File file = torrentFile.getFile();

            try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                long fileRemaining = torrentFile.getLength();
                long fileOffset = 0L;

                while (fileRemaining > 0) {
                    // 计算当前分片剩余空间
                    int bufferRemaining = pieceLength - pieceBuffer.position();
                    if (bufferRemaining == 0) {
                        // 分片缓冲区满，计算哈希并重置
                        sha1.update(pieceBuffer.array());
                        pieceSha1s.add(sha1.digest());
                        pieceBuffer.clear();
                        sha1.reset();
                        currentPieceIndex++;
                        log.debug("已计算分片 {} 的哈希（共 {} 个）", currentPieceIndex, totalPieces);
                    }

                    // 读取数据到缓冲区
                    int readLength = (int) Math.min(bufferRemaining, fileRemaining);
                    byte[] tempBuffer = new byte[readLength];
                    raf.seek(fileOffset);
                    int actualRead = raf.read(tempBuffer);
                    if (actualRead == -1) {
                        break; // 文件读取完毕
                    }

                    // 填充分片缓冲区
                    pieceBuffer.put(tempBuffer, 0, actualRead);
                    bytesProcessed += actualRead;
                    fileOffset += actualRead;
                    fileRemaining -= actualRead;
                }
            }
        }

        // 处理最后一个分片（可能不满）
        if (pieceBuffer.position() > 0) {
            // 截取实际数据长度，计算哈希
            byte[] lastPieceData = Arrays.copyOfRange(pieceBuffer.array(), 0, pieceBuffer.position());
            sha1.update(lastPieceData);
            pieceSha1s.add(sha1.digest());
            currentPieceIndex++;
        }

        // 校验分片数量是否匹配
        if (pieceSha1s.size() != totalPieces) {
            throw new IOException(String.format("分片哈希数量不匹配：计算出 %d 个，预期 %d 个",
                    pieceSha1s.size(), totalPieces));
        }

        log.info("分片哈希计算完成：共 {} 个分片", pieceSha1s.size());
        return pieceSha1s;
    }

    /**
     * 根据文件总大小计算最优分片长度（BT协议惯例）
     * 参考标准：<1GB → 256KB；1GB-5GB → 512KB；5GB-10GB → 1MB；>10GB → 2MB
     */
    private static int calculateOptimalPieceLength(long totalLength) {
        long totalGB = totalLength / (1024 * 1024 * 1024);
        if (totalGB < 1) {
            return 256 * 1024; // 256KB
        } else if (totalGB < 5) {
            return 512 * 1024; // 512KB
        } else if (totalGB < 10) {
            return 1024 * 1024; // 1MB
        } else {
            return 2 * 1024 * 1024; // 2MB
        }
    }

    /**
     * 计算文件相对于根目录的相对路径
     */
    private static String getRelativePath(File rootDir, File file) throws IOException {
        String rootPath = rootDir.getCanonicalPath();
        String filePath = file.getCanonicalPath();
        // 确保文件在根目录下
        if (!filePath.startsWith(rootPath)) {
            throw new IllegalArgumentException("文件 " + file + " 不在根目录 " + rootDir + " 下");
        }
        // 截取相对路径（去掉根目录部分，去掉开头的分隔符）
        String relativePath = filePath.substring(rootPath.length());
        if (relativePath.startsWith(File.separator)) {
            relativePath = relativePath.substring(1);
        }
        return relativePath;
    }

    /**
     * 递归列出目录下所有文件（按路径排序，保证一致性）
     */
    private static List<File> listAllFilesRecursively(File rootDir) {
        List<File> fileList = new ArrayList<>();
        File[] files = rootDir.listFiles();
        if (files == null) {
            return fileList;
        }
        // 按文件名排序，保证生成的种子哈希一致
        Arrays.sort(files, Comparator.comparing(File::getName));

        for (File file : files) {
            if (file.isDirectory()) {
                fileList.addAll(listAllFilesRecursively(file));
            } else {
                // 跳过隐藏文件/临时文件
                if (!file.getName().startsWith(".")) {
                    fileList.add(file);
                }
            }
        }
        return fileList;
    }


}
