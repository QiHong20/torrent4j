package com.torrent4j.model;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.Task;
import com.torrent4j.manager.event.TorrentListener;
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
     * @param ip
     * @param port
     */
    public void addAndConnectPeer(String ip, int port) {
        Peer peer = new Peer(ByteUtils.hex2Bytes(task.getInfoHash()), ip, port);
        task.addPeer(peer);
        task.connectToPeer(peer);
    }

    /**
     * 暂停任务（停止所有网络活动，但保持状态）
     */
//TODO    public void pause();

    /**
     * 停止任务
     */
    public void stop() {

    }

    public void removeTask() {
        task.getTaskManager().removeTask(task);
    }
}
