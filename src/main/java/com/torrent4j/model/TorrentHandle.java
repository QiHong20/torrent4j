package com.torrent4j.model;

import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.enums.PeerSource;
import com.torrent4j.enums.PiecePriority;
import com.torrent4j.enums.TorrentStatus;
import com.torrent4j.manager.Task;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import lombok.Getter;
import lombok.Setter;

import java.io.File;
import java.util.List;

public class TorrentHandle {
    @Setter
    @Getter
    private final Task task;

    public TorrentHandle(Task task) {
        this.task = task;
    }

    public MetadataInfo getMetadataInfo() {
        return task.getMetadataInfo();
    }

    /**
     * 手动添加一个节点
     *
     * @param ip   ip
     * @param port port
     */
    public void addAndConnectPeer(String ip, int port) {
        PendingPeer peer = new PendingPeer(ConnectionRole.CLIENT, PeerSource.USER_INPUT, ByteUtils.hex2Bytes(task.getInfoHash()), ip, port);
        task.connectToPeer(peer);
    }

    public void addAndConnectPeer(String ipAndPort) {


        NetUtils.IpPort ipPort = NetUtils.convertIpPort(ipAndPort);
        String ip = ipPort.getIp();
        int port = ipPort.getPort();
        addAndConnectPeer(ip, port);
    }

    public String infoHashHex() {
        return task.getInfoHash();
    }


    /**
     * 停止任务
     */
    public void stop() {
        task.stop();
    }

    public void removeTask() {
        task.getTaskManager().removeTask(task);
    }

    public boolean havePiece(int pieceIndex) {
        return task.havePiece(pieceIndex);
    }

    public TorrentStatus getStatus() {
        if (task.isVerifying()) {
            return TorrentStatus.CHECKING_FILES;
        } else if (task.isRunning() && progress() >= 1.0) {
            return TorrentStatus.SEEDING;
        } else if (task.isRunning() && progress() < 1.0d) {
            return TorrentStatus.DOWNLOADING;
        } else if (task.isStopped()) {
            return TorrentStatus.STOPPED;
        } else if (progress() >= 1.0 && !task.isRunning()) {
            return TorrentStatus.FINISHED;
        } else if (task.isPaused()) {
            return TorrentStatus.PAUSED;
        }
        throw new RuntimeException("unknown torrent status");
    }

    /**
     * 暂停任务（停止所有网络活动，但保持状态）
     */
    public void pause() {
        task.pause();
    }

    public void resume() {
        task.resume();
    }


    public void piecePriority(int pieceIndex, PiecePriority priority) {
        task.piecePriority(pieceIndex, priority);
    }

    public Long getFileSize(int fileIndex) {
        return getMetadataInfo().getFileSize(fileIndex);
    }

    public double progress() {
        return task.getDownloadPercent();
    }

    public List<AnnounceDhtNodeInfo> getAnnounceDhtNodeList() {
        return task.getTaskManager().getDhtManager().getAnnounceDhtList(task.getInfoHashBytes()).stream().map(AnnounceDhtNodeInfo::new).toList();
    }

    public Integer pieceCount() {
        if (task.getMetadataInfo() != null) {
            return task.getMetadataInfo().getPieceCount();
        } else {
            return 0;
        }
    }

    public Integer pieceLength() {
        if (task.getMetadataInfo() != null) {
            return task.getMetadataInfo().getPieceLength();
        } else {
            return 0;
        }
    }

    public List<Integer> downloadDonePieces() {
        return task.getPieceManager().getDownloadDonePieces();
    }

    public List<Integer> downloadingPieces() {
        return task.getPieceManager().getDownloadingPieces();
    }

    public void start() {
        task.start();
    }

    public void saveResumeData() {
        task.saveResumeData();
    }

    /**
     * 重新检查文件
     */
    public void checkFile() {
        //暂停
        task.pause();
        //校验文件
        task.getPieceManager().verifyFile();
        //恢复
        task.resume();
    }

    /**
     * 取消该任务
     */
    public void cancel() {
        task.shutdown();
        if (!task.getTaskConfig().isOnlyFetchMagnet()) {
            //删除恢复文件
            File resumeDataFile = task.getResumeFile();
            if (resumeDataFile.exists()) {
                resumeDataFile.delete();
            }
        }
        task.getTaskManager().removeTask(task);

    }

    /**
     * 总节点数 （已连接+未连接）
     */
    public int numPeers() {
        return task.getTaskPeersManager().getPeers().size();
    }

    /**
     * 当前已连接的正在做种（下载进度100%)的 peer
     */
    public int numSeeds() {
        return Math.toIntExact(task.getTaskPeersManager().getPeers()
                .stream()
                .filter(Peer::isConnecting)
                .filter(Peer::isSeed)
                .count());
    }

//    /**
//     * 已下载完成的peer
//     * @return
//     */
//    public int numComplete() {
//
//    }


    /**
     * 已连接的peer
     */
    public int numConnections() {
        return Math.toIntExact(task.getTaskPeersManager().getPeers().stream().filter(Peer::isConnecting).count());
    }

    public int numPieces() {
        if (task.getMetadataInfo() == null) {
            return -1;
        }
        return task.getMetadataInfo().getPieceCount();
    }

    public long totalUpload() {
        return task.getUpload();
    }

    public double shareRatio() {
        if (totalDownload() <= 0) {
            return 0;
        }
        return (double) totalUpload() / totalDownload();
    }

    /**
     * 总下载字节数（下载的piece总和）
     */
    public long totalDownload() {
        return task.getDownload();
    }

    public Boolean isPaddingFile(Integer index) {
        if (task.getMetadataInfo() == null) {
            return false;
        }
        return task.getMetadataInfo().isPaddingFile(index);
    }


    /**
     * 下载速度，单位B/s
     */
    public long downloadSpeed() {
        return task.getDownloadSpeed();
    }

    public long uploadSpeed() {
        return task.getUploadSpeed();
    }

    public List<PeerInfo> getAllPeers() {
        return task.getTaskPeersManager().getPeers().stream()
                .map(PeerInfo::new).toList();
    }

    public List<PeerInfo> getPeers() {
        return task.getTaskPeersManager().getPeers().stream()
                .filter(v -> v.getPeerId() != null)
                .map(PeerInfo::new).toList();
    }

    public List<PeerInfo> getActivePeers() {
        return task.getTaskPeersManager().getActivePeers().stream().map(PeerInfo::new).toList();
    }

    public PeerInfo getPeer(String ip, Integer port) {
        Peer peer = task.getTaskPeersManager().getPeer(ip, port);
        if (peer != null) {
            return new PeerInfo(peer);
        }
        return null;
    }

    public List<InteractionLogItem> getInteractionLog(String ip, Integer port) {
        Peer peer = task.getTaskPeersManager().getPeer(ip, port);
        return peer.getInteractionLog().stream().toList();
    }


    public List<FileProgress> fileProgress() {

        return task.getMetadataInfo().getFiles().stream().map(v -> {
            long beginOfTorrent = v.getBeginOfTorrent();
            long endOfTorrent = v.getEndOfTorrent();
            Long downloadBytes = task.getPieceManager().getDownloadBytes(beginOfTorrent, endOfTorrent);
            return new FileProgress(v.getIndex(), v.getLength(), downloadBytes);
        }).toList();


    }

    public List<Integer> finishedFiles() {
        if (task.getMetadataInfo() == null) {
            return List.of();
        }
        return task.getMetadataInfo().getFiles()
                .stream()
                .filter(TorrentFile::isCompleted)
                .map(TorrentFile::getIndex).toList();
    }
}
