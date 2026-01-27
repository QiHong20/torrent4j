package com.torrent4j.model;

import com.torrent4j.enums.ChokeCondition;
import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.enums.PeerSource;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import lombok.Data;
import lombok.Getter;

public class PeerInfo {

    @Getter
    private final String ip;
    @Getter
    private final int port;

    @Getter
    private String infoHash;
    @Getter
    private byte[] peerIdBytes;
    /**
     * 下载量 从对面下载的
     */
    @Getter
    private long download = 0;
    /**
     * 上传量 上传给对面的
     */
    @Getter
    private long upload = 0;

    @Getter
    private long downloadSpeed;
    @Getter
    private long uploadSpeed;
    /**
     * 对面总进度
     */
    @Getter
    private double progress;
    /**
     * metadata中的v
     */
    @Getter
    private String name;
    /**
     * 连接模式
     */
    @Getter
    private ConnectionMode connectionMode;
    /**
     * 是否加密
     */
    @Getter
    private boolean isEncrypted;

    @Getter
    private PeerInfoSessionStatus mySessionStatus;
    @Getter
    private PeerInfoSessionStatus peerSessionStatus;

    @Getter
    private PeerInfoState state;
    /**
     * 来源
     */
    @Getter
    private PeerSource source;

    @Getter
    private ConnectionRole role;

    /**
     * 分享率
     */
    @Getter
    private double peerShareRatio;

    /**
     * 正在请求的piece数量
     */
    @Getter
    private int requestingPieceCount;


    enum PeerInfoState {
        CONNECTING,
        CONNECTED,
        DISCONNECTED
    }


    @Data
    public static class PeerInfoSessionStatus {
        /**
         * 是否被阻塞
         */
        private Boolean isChoked = true;
        /**
         * 是否感兴趣
         */
        private Boolean isInterested = false;

        private ChokeCondition chokeCondition;

    }


    public PeerInfo(Peer peer) {

        this.ip = peer.getIp();
        this.port = peer.getPort();
        this.peerIdBytes = peer.getPeerId();
        this.connectionMode = peer.getConnectionMode();
        this.name = peer.getClientName();
        this.progress = peer.getProgress();
        this.download = peer.getDownloaded().get();
        this.upload = peer.getUploaded().get();
        this.downloadSpeed = peer.getDownloadSpeed();
        this.uploadSpeed = peer.getUploadSpeed();
        this.isEncrypted = peer.getPeerMessageEncryption() != null;
        this.mySessionStatus = new PeerInfoSessionStatus();
        this.mySessionStatus.setIsChoked(peer.getMyPeerSessionInfo() != null ? peer.getMyPeerSessionInfo().getIsChoked() : false);
        this.mySessionStatus.setIsInterested(peer.getMyPeerSessionInfo() != null ? peer.getMyPeerSessionInfo().getIsInterested() : false);
        this.mySessionStatus.setChokeCondition(peer.getMyPeerSessionInfo() != null ? peer.getMyPeerSessionInfo().getChokeCondition() : null);

        this.peerSessionStatus = new PeerInfoSessionStatus();
        this.peerSessionStatus.setIsChoked(peer.getPeerSessionInfo() != null ? peer.getPeerSessionInfo().getIsChoked() : false);
        this.peerSessionStatus.setIsInterested(peer.getPeerSessionInfo() != null ? peer.getPeerSessionInfo().getIsInterested() : false);
        this.peerSessionStatus.setChokeCondition(peer.getPeerSessionInfo() != null ? peer.getPeerSessionInfo().getChokeCondition() : null);
        
        // 状态
        this.state = peer.isConnecting() ? PeerInfoState.CONNECTED : PeerInfoState.DISCONNECTED;
        this.role = peer.getRole();
        // 来源
        this.source = peer.getSource();
        this.infoHash = ByteUtils.bytes2HexString(peer.getFileNodeId());
        this.requestingPieceCount = peer.getRequestingPieceCount();
        this.peerShareRatio = peer.getPeerShareRatio();
    }

    public PeerInfo(byte[] ip, byte[] port) {
        this.ip = NetUtils.convertIp(ip);
        this.port = NetUtils.convertPort(port);
    }

    public PeerInfo(String ip, int port) {
        this.ip = ip;
        this.port = port;
    }

    public boolean isIpv4() {
        return NetUtils.parseIpToBytes(ip).length == 4;
    }

    public boolean isIpv6() {
        return NetUtils.parseIpToBytes(ip).length == 16;
    }

    public String getIpPort() {
        return NetUtils.convertIpPort(ip, port);
    }

}
