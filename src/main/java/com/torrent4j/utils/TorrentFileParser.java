package com.torrent4j.utils;

import com.torrent4j.model.TorrentFile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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
