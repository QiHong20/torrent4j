package com.torrent4j.model;

import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import com.torrent4j.utils.bencode.NumberBEncodeElement;
import com.torrent4j.utils.bencode.StringBEncodeElement;
import lombok.Getter;
import lombok.Setter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class TorrentResumeData {

    /**
     * info_hash
     */
    @Getter
    @Setter
    private byte[] infoHash;
    /**
     * 已下载完成的piece
     */
    @Getter
    @Setter
    private List<Integer> completedPieces;
    /**
     * 正在下载中的 piece
     * key:pieceId
     * value:已完成的block Map
     */
    @Getter
    @Setter
    private Map<Integer, Map<Integer, byte[]>> downloadingPieces;
    /**
     * 当前活跃的activePeers
     */
    @Getter
    @Setter
    private List<PeerInfo> activePeers;

    @Getter
    @Setter
    private long totalDownload;

    @Getter
    @Setter
    private long totalUpload;


    /**
     * 获取resumeData ，同时会将block落地至resumeData 尾部
     */
    public byte[] toData() {
        try {
            Map<String, Object> data = Maps.newHashMap();
            data.put("info_hash", infoHash);
            data.put("total_download", totalDownload);
            data.put("total_upload", totalUpload);
            data.put("completed_pieces", completedPieces);
            // 下载中的piece 存储方式 pieceIndex:blockIndex:blockLength
            List<String> downloadingPiecesBlocksList = new ArrayList<>();
            ByteArrayOutputStream blockBaos = new ByteArrayOutputStream();
            for (Integer pieceIndex : downloadingPieces.keySet()) {
                Map<Integer, byte[]> blockMap = downloadingPieces.get(pieceIndex);

                for (Integer blockIndex : blockMap.keySet()) {
                    downloadingPiecesBlocksList.add(String.format("%d:%d:%d", pieceIndex, blockIndex, blockMap.get(blockIndex).length));
                    blockBaos.write(blockMap.get(blockIndex));
                }
            }
            data.put("downloadingPieces", downloadingPiecesBlocksList);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            activePeers.stream()
                    .filter(PeerInfo::isIpv4)

                    .forEach(v -> {
                        try {
                            baos.write(NetUtils.parseIpToBytes(v.getIp()));
                            baos.write(NetUtils.parsePortToBytes(v.getPort()));
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });

            data.put("active_peers", baos.toByteArray());
            ByteArrayOutputStream baos6 = new ByteArrayOutputStream();
            activePeers.stream()
                    .filter(PeerInfo::isIpv6)
                    .forEach(v -> {
                        try {
                            baos6.write(NetUtils.parseIpToBytes(v.getIp()));
                            baos6.write(NetUtils.parsePortToBytes(v.getPort()));
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
            data.put("active_peers6", baos6.toByteArray());
            baos.close();
            baos6.close();
            byte[] encode = BEncodeParser.encode(data);
            return ByteUtils.concat(encode, blockBaos.toByteArray());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * 从resumeData中获取数据 ，同时会将block数据从文件恢复
     */
    public static TorrentResumeData fromData(byte[] data) {

        return fromData(new ByteArrayInputStream(data));
    }

    public static TorrentResumeData fromData(InputStream is) {
        TorrentResumeData resumeData = new TorrentResumeData();
        DictBEncodeElement map = (DictBEncodeElement) BEncodeParser.decode(is);
        resumeData.infoHash = BEncodeParser.getBytes(map, "info_hash");
        //获取已完成的piece
        resumeData.completedPieces = BEncodeParser.getList(map, "completed_pieces").stream().map(v -> {
            if (v instanceof NumberBEncodeElement bEncodeElement) {
                return bEncodeElement.getInt();
            }
            return -1;
        }).filter(v -> v > -1).toList();
        // 解析并获取peer信息
        byte[] activePeers = BEncodeParser.getBytes(map, "active_peers");

        List<PeerInfo> peerInfoList = new ArrayList<>();
        resumeData.activePeers = peerInfoList;
        if (activePeers != null) {
            for (int i = 0; i < activePeers.length; i += 6) {
                peerInfoList.add(new PeerInfo(Arrays.copyOfRange(activePeers, i, i + 4), Arrays.copyOfRange(activePeers, i + 4, i + 6)));
            }
        }
        byte[] activePeers6 = BEncodeParser.getBytes(map, "active_peers6");
        if (activePeers6 != null) {
            for (int i = 0; i < activePeers6.length; i += 18) {
                peerInfoList.add(new PeerInfo(Arrays.copyOfRange(activePeers6, i, i + 16), Arrays.copyOfRange(activePeers6, i + 16, i + 18)));
            }
        }
        // 解析并获取block数据
        List<BEncodeElement> downloadingPiecesBencode = BEncodeParser.getList(map, "downloadingPieces");

        List<String> pieceIndexBlockIndexLengthList = downloadingPiecesBencode.stream().map(v -> {
            if (v instanceof StringBEncodeElement stringBEncodeElement) {
                return stringBEncodeElement.getString(StandardCharsets.US_ASCII);
            }
            return null;

        }).filter(Objects::nonNull).toList();
        byte[] restBytes = map.getRestBytes();

        int index = 0;
        Map<Integer, Map<Integer, byte[]>> downloadingPieces = Maps.newHashMap();
        for (String pieceIndexBlockIndexLength : pieceIndexBlockIndexLengthList) {

            String[] split = pieceIndexBlockIndexLength.split(":");

            Integer pieceIndex = Integer.parseInt(split[0]);
            Integer blockIndex = Integer.parseInt(split[1]);
            int blockLength = Integer.parseInt(split[2]);

            Map<Integer, byte[]> blockDataMap = downloadingPieces.computeIfAbsent(pieceIndex, v -> Maps.newHashMap());

            if (restBytes != null) {
                byte[] blockData = Arrays.copyOfRange(restBytes, index, index + blockLength);
                blockDataMap.put(blockIndex, blockData);
            }

            index += blockLength;
        }
        resumeData.downloadingPieces = downloadingPieces;
        resumeData.totalDownload = BEncodeParser.getLong(map, "total_download");
        resumeData.totalUpload = BEncodeParser.getLong(map, "total_upload");
        return resumeData;
    }


    public static void main(String[] args) {
        TorrentResumeData resumeData = new TorrentResumeData();
        resumeData.infoHash = "1234567890123456789012345678901234567890".getBytes();
        resumeData.completedPieces = Lists.newArrayList(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        resumeData.activePeers = Lists.newArrayList(new PeerInfo("192.168.1.1", 6881),
                new PeerInfo("240e:390:48ca:7a41:f74:788e:3cbf:f4c4", 6881),
                new PeerInfo("192.168.1.2", 6881));
        HashMap<Integer, Map<Integer, byte[]>> downloadingPieces1 = Maps.newHashMap();
        HashMap<Integer, byte[]> value = Maps.newHashMap();
        value.put(1, "1234567890123456789012345678901234567890".getBytes());
        value.put(2, "1234567890123456789012345678901234567890".getBytes());
        value.put(3, "1234567890123456789012345678901234567890".getBytes());
        downloadingPieces1.put(1, value);


        HashMap<Integer, byte[]> value2 = Maps.newHashMap();
        value2.put(1, "2222222".getBytes());
        value2.put(2, "3333333".getBytes());
        value2.put(3, "44444444".getBytes());
        downloadingPieces1.put(1, value2);
        resumeData.downloadingPieces = downloadingPieces1;

        byte[] data = resumeData.toData();
        TorrentResumeData resumeData1 = TorrentResumeData.fromData(data);
        System.out.println(ByteUtils.bytes2HexString(resumeData1.getInfoHash()));
        System.out.println(resumeData1.getCompletedPieces());
        for (PeerInfo activePeer : resumeData1.getActivePeers()) {
            System.out.println(String.format("%s:%s", activePeer.getIp(), activePeer.getPort()));
        }
        resumeData1.getDownloadingPieces().forEach((k, v) -> {
            v.forEach((k1, v1) -> {
                System.out.println(String.format("%s=>%s:%s=>%s", k, k1, v1.length, new String(v1)));
            });
        });
    }
}
