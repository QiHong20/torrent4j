package com.torrent4j.model;

import com.torrent4j.enums.FilePriority;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.TorrentUtils;
import com.torrent4j.utils.bencode.ArrayBEncodeElement;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import com.torrent4j.utils.bencode.StringBEncodeElement;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

@Slf4j
public class MetadataInfo {
    private DictBEncodeElement torrentInfo;
    @Getter
    private DictBEncodeElement metadata;

    @Getter
    private final byte[] infoHash;

    @Getter
    private final String name;
    /**
     * 每个piece的大小
     */
    @Getter
    private final int pieceLength;
    /**
     * pieces
     */
    private final byte[] pieces;
    /**
     * 总长度
     */
    @Getter
    private final long totalLength;
    @Getter
    private final List<TorrentFile> files;
    /**
     * 是否单文件
     */
    private final boolean isSingleFile;


    @Getter
    private List<String> announceList = new ArrayList<>();

    @Getter
    private Long creationDate;

    @Getter
    private String comment;

    @Getter
    private String magnet;


    public byte[] getMetadataBytes() {
        return metadata.getData();
    }

    public Integer numFiles() {
        return files.size();
    }

    public Integer numPieces() {
        return getPieceCount();
    }

    public Integer pieceLength() {
        return pieceLength;
    }

    public long totalSize() {
        return totalLength;
    }

    public String name() {
        return name;
    }

    /**
     * 获取piece的sha1
     *
     * @param pieceIndex piece索引
     */
    public byte[] getPieceSha1(int pieceIndex) {
        return Arrays.copyOfRange(pieces, pieceIndex * 20, (pieceIndex + 1) * 20);
    }

    public Long getFileSize(int fileIndex) {
        return getFiles().get(fileIndex).getLength();
    }

    private MetadataInfo(byte[] metadataBytes) {

        BEncodeElement decode = BEncodeParser.decode(metadataBytes);
        if (decode instanceof DictBEncodeElement metadata) {
            this.metadata = metadata;

            this.name = BEncodeParser.getString(this.metadata, "name", StandardCharsets.UTF_8);

            this.pieceLength = BEncodeParser.getInt(this.metadata, "piece length");

            this.pieces = BEncodeParser.getBytes(this.metadata, "pieces");

            this.infoHash = TorrentUtils.getInfoHash(metadataBytes);
            // 判断是单文件还是多文件
            if (this.metadata.containsKey("length")) {
                // 单文件模式
                this.isSingleFile = true;
                this.totalLength = BEncodeParser.getLong(this.metadata, "length");
                this.files = Collections.singletonList(new TorrentFile(0, this.name, this.totalLength, 0));
            } else {
                // 多文件模式
                this.isSingleFile = false;
                this.files = parseFiles(this.metadata);
                this.totalLength = calculateTotalLength();
            }
        } else {
            throw new RuntimeException("未解析出来");
        }


    }

    public MetadataInfo(String torrentFile) {
        this(new File(torrentFile));
    }

    public MetadataInfo(File torrentFile) {
        try {
            byte[] data = Files.readAllBytes(torrentFile.toPath());
            BEncodeElement decode = BEncodeParser.decode(data);
            if (decode instanceof DictBEncodeElement torrentInfo) {
                this.torrentInfo = torrentInfo;
                if (this.torrentInfo.get("info") instanceof DictBEncodeElement info) {
                    this.metadata = info;
                } else {
                    throw new RuntimeException("未解析出metadata");

                }
                this.infoHash = calculateInfoHash(this.metadata.getData());

                this.creationDate = BEncodeParser.getLong(this.torrentInfo, "creation date");
                this.comment = BEncodeParser.getString(this.torrentInfo, "comment", StandardCharsets.UTF_8);
                this.magnet = BEncodeParser.getString(this.torrentInfo, "magnet", StandardCharsets.UTF_8);

                String announce = BEncodeParser.getString(this.torrentInfo, "announce", StandardCharsets.UTF_8);
                if (announce != null) {
                    this.announceList.add(announce);
                }

                List<BEncodeElement> announceList = BEncodeParser.getList(this.torrentInfo, "announce-list");
                if (announceList != null) {
                    for (BEncodeElement element : announceList) {
                        if (element instanceof StringBEncodeElement stringBEncodeElement) {
                            String string = stringBEncodeElement.getString(StandardCharsets.UTF_8);
                            if (!this.announceList.contains(string)) {
                                this.announceList.add(string);
                            }

                        } else if (element instanceof ArrayBEncodeElement arrayBEncodeElement) {
                            for (BEncodeElement bEncodeElement : arrayBEncodeElement.getList()) {
                                if (bEncodeElement instanceof StringBEncodeElement stringBEncodeElement) {
                                    String string = stringBEncodeElement.getString(StandardCharsets.UTF_8);
                                    if (!this.announceList.contains(string)) {
                                        this.announceList.add(string);
                                    }
                                }
                            }
                        }
                    }
                }

                new Date(BEncodeParser.getLong(this.torrentInfo, "creation date") * 1000);


                this.name = BEncodeParser.getString(info, "name", StandardCharsets.UTF_8);
                this.pieceLength = BEncodeParser.getInt(info, "piece length");
                this.pieces = BEncodeParser.getBytes(info, "pieces");
                // 判断是单文件还是多文件
                if (info.containsKey("length")) {
                    // 单文件模式
                    this.isSingleFile = true;
                    this.totalLength = BEncodeParser.getLong(info, "length");
                    this.files = Collections.singletonList(new TorrentFile(0, name, totalLength, 0));
                } else {
                    // 多文件模式
                    this.isSingleFile = false;
                    this.files = parseFiles(info);
                    this.totalLength = calculateTotalLength();
                }
            } else {
                throw new RuntimeException("未解析出来");
            }
            log.info("解析torrentFile successed,infoHash:{},name:{}", ByteUtils.bytes2HexString(infoHash), name);


        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private byte[] calculateInfoHash(byte[] data) throws IOException {

        // 计算SHA1哈希
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-1");
            return digest.digest(data);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException("SHA-1 algorithm not available", e);
        }


    }

    private List<TorrentFile> parseFiles(DictBEncodeElement info) {
        List<TorrentFile> fileList = new ArrayList<>();

        List<BEncodeElement> filesData = BEncodeParser.getList(info, "files");

        long begin = 0;
        int index = 0;
        for (BEncodeElement fileData : filesData) {
            if (fileData instanceof DictBEncodeElement fileDataDict) {
                long length = BEncodeParser.getLong(fileDataDict, "length");
                List<BEncodeElement> path1 = BEncodeParser.getList(fileDataDict, "path");
                List<String> path2 = path1.stream().map(v -> {
                    if (v instanceof StringBEncodeElement stringBEncodeElement) {
                        return stringBEncodeElement.getString(StandardCharsets.UTF_8);
                    } else {
                        throw new RuntimeException("未解析出来");
                    }
                }).toList();
                fileList.add(new TorrentFile(index++, path2, length, begin));
                begin += length;
            }


        }

        return fileList;
    }

    private long calculateTotalLength() {
        return files.stream().mapToLong(TorrentFile::getLength).sum();
    }


    public int getPieceCount() {
        return pieces.length / 20;
    }

    public String getInfoHashHex() {
        return bytesToHex(infoHash);
    }


    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return String.format("Metainfo{name='%s', size=%d, pieces=%d, files=%d}",
                name, totalLength, getPieceCount(), files.size());
    }

    public long getMetadataSize() {
        return this.metadata.getData().length;
    }


    public String getFilePath(int fileIndex) {
        if (isSingleFile) {
            return this.files.get(fileIndex).getFullPath();
        } else {
            return new File(name, this.files.get(fileIndex).getFullPath()).getPath();
        }
    }

    public void setFilePriorities(Map<Integer, FilePriority> filePrioritieMap) {
        for (Integer index : filePrioritieMap.keySet()) {
            FilePriority priority = filePrioritieMap.get(index);
            files.get(index).setPriority(priority);
        }
    }

    public void setDefaultFilePriority(FilePriority defaultFilePriority) {
        for (TorrentFile file : files) {
            file.setPriority(defaultFilePriority);
        }
    }

    public static MetadataInfo getMetadataInfo(File file) {
        return new MetadataInfo(file);
    }

    public static MetadataInfo getMetadataInfo(byte[] data) {
        return new MetadataInfo(data);
    }

    public String getAnnounce() {
        if (this.announceList != null && !this.announceList.isEmpty()) {
            return this.announceList.get(0);
        }
        return null;
    }
}
