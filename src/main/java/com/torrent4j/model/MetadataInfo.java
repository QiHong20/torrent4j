package com.torrent4j.model;

import com.torrent4j.utils.BencodingParser;
import com.torrent4j.utils.TorrentUtils;
import lombok.Data;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Data
public class MetadataInfo {
    private BencodingParser.DictBEncodeElement torrentInfo;
    private BencodingParser.DictBEncodeElement metadata;

    private final byte[] infoHash;
    private final String name;
    /**
     * 每个piece的大小
     */
    private final int pieceLength;
    /**
     * pieces
     */
    private final byte[] pieces;
    /**
     * 总长度
     */
    private final long totalLength;

    private final List<TorrentFile> files;
    /**
     * 是否单文件
     */
    private final boolean isSingleFile;


    private String announce;

    /**
     * 获取piece的sha1
     *
     * @param pieceIndex piece索引
     */
    public byte[] getPieceSha1(int pieceIndex) {
        //TODO 待确认
        return Arrays.copyOfRange(pieces, pieceIndex * 20, (pieceIndex + 1) * 20);
    }


    public MetadataInfo(byte[] metadataBytes) {

        BencodingParser.BEncodeElement decode = BencodingParser.decode(metadataBytes);
        if (decode instanceof BencodingParser.DictBEncodeElement metadata) {
            this.metadata = metadata;

            this.name = BencodingParser.getString(this.metadata, "name", StandardCharsets.UTF_8);

            this.pieceLength = BencodingParser.getInt(this.metadata, "piece length");

            this.pieces = BencodingParser.getBytes(this.metadata, "pieces");

            this.infoHash = TorrentUtils.getInfoHash(metadataBytes);
            // 判断是单文件还是多文件
            if (this.metadata.containsKey("length")) {
                // 单文件模式
                this.isSingleFile = true;
                this.totalLength = BencodingParser.getLong(this.metadata, "length");
                this.files = Collections.singletonList(new TorrentFile(this.name, this.totalLength, 0));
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
            BencodingParser.BEncodeElement decode = BencodingParser.decode(data);
            if (decode instanceof BencodingParser.DictBEncodeElement torrentInfo) {
                this.torrentInfo = torrentInfo;

                if (this.torrentInfo.get("info") instanceof BencodingParser.DictBEncodeElement info) {
                    this.metadata = info;
                } else {
                    throw new RuntimeException("未解析出metadata");
                }
                this.infoHash = calculateInfoHash(this.metadata.getData());
                this.announce = BencodingParser.getString(this.metadata, "announce", StandardCharsets.UTF_8);
                this.name = BencodingParser.getString(info, "name", StandardCharsets.UTF_8);
                this.pieceLength = BencodingParser.getInt(info, "piece length");
                this.pieces = BencodingParser.getBytes(info, "pieces");

                // 判断是单文件还是多文件
                if (info.containsKey("length")) {
                    // 单文件模式
                    this.isSingleFile = true;
                    this.totalLength = BencodingParser.getLong(info, "length");
                    this.files = Collections.singletonList(new TorrentFile(name, totalLength, 0));
                } else {
                    // 多文件模式
                    this.isSingleFile = false;
                    this.files = parseFiles(info);
                    this.totalLength = calculateTotalLength();
                }
            } else {
                throw new RuntimeException("未解析出来");
            }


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

    private List<TorrentFile> parseFiles(BencodingParser.DictBEncodeElement info) {
        List<TorrentFile> fileList = new ArrayList<>();

        List<BencodingParser.BEncodeElement> filesData = BencodingParser.getList(info, "files");

        long begin = 0;
        for (BencodingParser.BEncodeElement fileData : filesData) {
            if (fileData instanceof BencodingParser.DictBEncodeElement fileDataDict) {
                long length = BencodingParser.getLong(fileDataDict, "length");
                List<BencodingParser.BEncodeElement> path1 = BencodingParser.getList(fileDataDict, "path");
                List<String> path2 = path1.stream().map(v -> {
                    if (v instanceof BencodingParser.StringBEncodeElement stringBEncodeElement) {
                        return stringBEncodeElement.getString(StandardCharsets.UTF_8);
                    } else {
                        throw new RuntimeException("未解析出来");
                    }
                }).toList();
                fileList.add(new TorrentFile(path2, length, begin));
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
}
