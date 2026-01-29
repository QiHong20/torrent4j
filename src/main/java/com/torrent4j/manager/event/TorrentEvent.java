package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import com.torrent4j.model.PeerInfo;
import com.torrent4j.model.TorrentFile;
import com.torrent4j.model.TorrentHandle;

import java.util.List;

/**
 * 任务事件 对象
 */
public abstract class TorrentEvent extends Event {


    private final Task task;


    public TorrentEvent(Task task) {
        this.task = task;
    }

    public TorrentHandle handle() {
        return new TorrentHandle(task);
    }

    public String taskName() {
        return task.name();
    }

    /**
     * 内存中块缓存总大小
     */
    public long memoryBlockCacheBytes() {
        return task.getPieceManager().getMemoryBlockCacheBytes();
    }

    public List<Integer> downloadingPieces() {
        return task.getPieceManager().getDownloadingPieces();
    }

    public double downloadingPercent(int pieceIndex) {
        return task.getPieceManager().getDownloadingPercent(pieceIndex);
    }


    public List<Integer> downloadDonePieces() {
        return task.getPieceManager().getDownloadDonePieces();

    }

    public Integer totalPieceCount() {

        try {
            return task.getPieceManager().getMetadataInfo().getPieceCount();
        } catch (Exception e) {
            return -1;
        }
    }

    public List<PeerInfo> getPeers() {
        return task.getTaskPeersManager().getPeers().stream().map(PeerInfo::new).toList();
    }

    public List<PeerInfo> getActivePeers() {
        return task.getTaskPeersManager().getActivePeers().stream().map(PeerInfo::new).toList();
    }

    public byte[] getInfoHash() {
        return task.getInfoHashBytes();
    }
    public List<Integer> finishedFiles() {
        return task.getMetadataInfo().getFiles()
                .stream()
                .filter(TorrentFile::isCompleted)
                .map(TorrentFile::getIndex).toList();
    }
}
