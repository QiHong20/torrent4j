package com.torrent4j.utils;

import com.torrent4j.model.TorrentFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class TorrentFileParser {
    public static class TorrentInfo {
        public String name;
        public long pieceLength;
        public List<byte[]> pieceHashes;
        public List<TorrentFile> files;
        public boolean isSingleFile;

        // 计算总大小
        public long getTotalLength() {
            if (isSingleFile) {
                return files.get(0).length;
            }
            return files.stream().mapToLong(f -> f.length).sum();
        }

        // 计算分片数量
        public int getPieceCount() {
            return pieceHashes.size();
        }
    }

    public TorrentInfo parseTorrentFile(byte[] torrentData) throws IOException {
        Map<String, Object> torrentDict = (Map<String, Object>) Bencoding.decode(torrentData);

        TorrentInfo info = new TorrentInfo();

        // 解析基本信息
        String announce = (String) torrentDict.get("announce");
        Map<String, Object> infoDict = (Map<String, Object>) torrentDict.get("info");

        info.name = (String) infoDict.get("name");
        info.pieceLength = (Long) infoDict.get("piece length");

        // 解析分片哈希
        String piecesStr = (String) infoDict.get("pieces");
        info.pieceHashes = parsePieceHashes(piecesStr);

        // 判断单文件还是多文件
        if (infoDict.containsKey("length")) {
            // 单文件模式
            info.isSingleFile = true;
            TorrentFile file = new TorrentFile();
            file.length = (Long) infoDict.get("length");
            file.path = List.of(info.name);  // 路径就是文件名
            info.files = List.of(file);
        } else {
            // 多文件模式
            info.isSingleFile = false;
            List<Map<String, Object>> filesList = (List<Map<String, Object>>) infoDict.get("files");
            info.files = new ArrayList<>();

            for (Map<String, Object> fileDict : filesList) {
                TorrentFile file = new TorrentFile();
                file.length = (Long) fileDict.get("length");

                @SuppressWarnings("unchecked")
                List<String> path = (List<String>) fileDict.get("path");
                file.path = path;

                info.files.add(file);
            }
        }

        return info;
    }

    private List<byte[]> parsePieceHashes(String pieces) {
        List<byte[]> hashes = new ArrayList<>();
        byte[] piecesBytes = pieces.getBytes(StandardCharsets.US_ASCII);

        if (piecesBytes.length % 20 != 0) {
            throw new IllegalArgumentException("Pieces length must be multiple of 20");
        }

        for (int i = 0; i < piecesBytes.length; i += 20) {
            byte[] hash = Arrays.copyOfRange(piecesBytes, i, i + 20);
            hashes.add(hash);
        }

        return hashes;
    }
}
