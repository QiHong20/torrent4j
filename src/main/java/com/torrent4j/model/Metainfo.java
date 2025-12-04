package com.torrent4j.model;

import com.torrent4j.utils.Bencoding;
import lombok.Data;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Data
public class Metainfo {
    private final Map<String, Object> metadata;
    private final byte[] infoHash;
    private final String name;
    private final long pieceLength;
    private final byte[] pieces;
    private final long totalLength;
    private final List<TorrentFile> files;
    private final boolean isSingleFile;
    private final String announce;

    public Metainfo(File torrentFile) throws IOException {
        byte[] data = Files.readAllBytes(torrentFile.toPath());
        this.metadata = (Map<String, Object>) Bencoding.decode(data);
        this.infoHash = calculateInfoHash();
        this.announce = (String) metadata.get("announce");

        Map<String, Object> info = (Map<String, Object>) metadata.get("info");
        this.name = (String) info.get("name");
        this.pieceLength = (Long) info.get("piece length");
        this.pieces = ((String) info.get("pieces")).getBytes(StandardCharsets.US_ASCII);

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

    private byte[] calculateInfoHash() throws IOException {
        Map<String, Object> info = (Map<String, Object>) metadata.get("info");

        // 关键：必须使用原始编码数据，不能重新编码
        // 在实际实现中，应该直接从torrent文件中提取info部分的原始字节
        byte[] encodedInfo = Bencoding.encode(info);

        // 计算SHA1哈希
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-1");
            return digest.digest(encodedInfo);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException("SHA-1 algorithm not available", e);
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


    public int getPieceCount() { return pieces.length / 20; }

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
