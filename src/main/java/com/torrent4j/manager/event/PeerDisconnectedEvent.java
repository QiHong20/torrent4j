package com.torrent4j.manager.event;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.Task;
import lombok.Getter;

/**
 * Peer断开连接事件（与Peer的连接中断时触发）
 */
public class PeerDisconnectedEvent extends TorrentEventData {


    @Getter
    private final String disconnectReason; // 断开原因（如超时、主动关闭、网络异常等）
    @Getter
    private final Long connectionDurationMs; // 连接持续时间（毫秒）
    @Getter
    private final Peer peer;

    public PeerDisconnectedEvent(Peer peer, Task task, String disconnectReason, Long connectionDurationMs) {
        super(task);
        this.disconnectReason = disconnectReason;
        this.peer = peer;
        this.connectionDurationMs = connectionDurationMs;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.PEER_DISCONNECTED;
    }
}
