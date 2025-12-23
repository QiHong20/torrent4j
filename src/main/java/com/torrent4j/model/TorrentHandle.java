package com.torrent4j.model;

import com.torrent4j.dht.model.PendingPeer;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.enums.PiecePriority;
import com.torrent4j.manager.Task;
import com.torrent4j.manager.taskevent.TorrentListener;
import com.torrent4j.utils.ByteUtils;
import lombok.Setter;

public class TorrentHandle {
    @Setter
    private final Task task;

    public TorrentHandle(Task task) {
        this.task = task;
    }

    public MetadataInfo getMetadataInfo() {
        return task.getMetadataInfo();
    }

    public void addListener(TorrentListener listener) {
        this.task.addListener(listener);
    }

    public void removeListener(TorrentListener listener) {
        this.task.removeListener(listener);
    }

    /**
     * 手动添加一个节点
     *
     * @param ip   ip
     * @param port port
     */
    public void addAndConnectPeer(String ip, int port) {
        PendingPeer peer = new PendingPeer(ConnectionRole.CLIENT, ByteUtils.hex2Bytes(task.getInfoHash()), ip, port);
        task.connectToPeer(peer);
    }

    public void addAndConnectPeer(String ipAndPort) {

        if (!ipAndPort.contains(":")) {
            throw new RuntimeException("应该输入ip:port");
        }
        String[] split = ipAndPort.split(":");
        String ip = split[0];
        int port = Integer.parseInt(split[1]);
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

    public boolean isValid() {
        return task.isValid();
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
        return task.getDownloadRate();
    }

    public Integer pieceCount() {
        return task.getMetadataInfo().getPieceCount();
    }
    public void start() {
        task.start();
    }

}
