package com.torrent4j.model;

import com.torrent4j.utils.Bencoding;
import com.torrent4j.utils.BencodingParser;
import com.torrent4j.utils.TorrentUtils;
import lombok.Data;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

@Data
public class MetadataInfo {
    private Map<String, Object> metadata;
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
        Map<String, Object> info = (Map<String, Object>) Bencoding.decode(metadataBytes);
        this.name = Bencoding.getMapString(info, "name", StandardCharsets.UTF_8);

        this.pieceLength = Bencoding.getMapInt(info, "piece length");
        this.pieces = Bencoding.getMapBytes(info, "pieces");
        this.infoHash = TorrentUtils.getInfoHash(metadataBytes);
        // 判断是单文件还是多文件
        if (info.containsKey("length")) {
            // 单文件模式
            this.isSingleFile = true;
            this.totalLength = (Long) info.get("length");
            this.files = Collections.singletonList(new TorrentFile(name, totalLength));
        } else {
            // 多文件模式
            this.isSingleFile = false;
            this.files = parseFiles(info);
            this.totalLength = calculateTotalLength();
        }


    }

    public MetadataInfo(String torrentFile) {
        this(new File(torrentFile));
    }

    public MetadataInfo(File torrentFile) {
        try {
            byte[] data = Files.readAllBytes(torrentFile.toPath());
            this.metadata = (Map<String, Object>) Bencoding.decode(data);

            this.infoHash = calculateInfoHash(data);
            this.announce = Bencoding.getMapString(metadata, "announce", StandardCharsets.UTF_8);
            Map<String, Object> info = (Map<String, Object>) metadata.get("info");
            this.name = Bencoding.getMapString(info, "name", StandardCharsets.UTF_8);
            this.pieceLength = Bencoding.getMapInt(info, "piece length");
            this.pieces = Bencoding.getMapBytes(info, "pieces");

            // 判断是单文件还是多文件
            if (info.containsKey("length")) {
                // 单文件模式
                this.isSingleFile = true;
                this.totalLength = Bencoding.getMapLong(info, "length");
                this.files = Collections.singletonList(new TorrentFile(name, totalLength));
            } else {
                // 多文件模式
                this.isSingleFile = false;
                this.files = parseFiles(info);
                this.totalLength = calculateTotalLength();
            }

        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private byte[] calculateInfoHash(byte[] data) throws IOException {
        BencodingParser.BEncodeElement decode = BencodingParser.decode(data);
        if (decode instanceof BencodingParser.DictBEncodeElement dictBEncodeElement) {
            BencodingParser.BEncodeElement infoElement = dictBEncodeElement.get("info");
            byte[] infoDataBytes = infoElement.getData();

            // 计算SHA1哈希
            try {
                java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-1");
                return digest.digest(infoDataBytes);
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IOException("SHA-1 algorithm not available", e);
            }
        } else {
            throw new RuntimeException("info element not found");
        }


    }

    private List<TorrentFile> parseFiles(Map<String, Object> info) {
        List<TorrentFile> fileList = new ArrayList<>();
        List<Map<String, Object>> filesData = (List<Map<String, Object>>) info.get("files");

        for (Map<String, Object> fileData : filesData) {
            long length = (Long) fileData.get("length");
            @SuppressWarnings("unchecked")
            List<String> path = (List<String>) fileData.get("path");
            fileList.add(new TorrentFile(path, length));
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
        throw new RuntimeException("暂未实现");
    }
}
