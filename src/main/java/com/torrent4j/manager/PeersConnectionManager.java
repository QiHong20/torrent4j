package com.torrent4j.manager;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.manager.event.PeerTcpConnectedEvent;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelFuture;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 节点连接管理器（任务的
 */
@Slf4j
public class PeersConnectionManager {


    private final TcpConnectionManager tcpConnectionManager;
    @Getter
    private final Task task;

//    private final List<Peer> peerList = Collections.synchronizedList(new ArrayList<>());

    // 1. 替换为 CopyOnWriteArrayList（读多写少+迭代安全，替代 synchronizedList）
    private final List<Peer> peerList = new CopyOnWriteArrayList<>();


    /**
     * 广播消息
     *
     * @param message   消息
     * @param predicate 筛选条件
     */
    public void broadcastMessage(ByteBuf message, Predicate<Peer> predicate) {
        peerList.stream()
                .filter(predicate)
                .filter(v -> v.getChannel() != null)
                .filter(v -> v.getChannel().isActive())
                .forEach(v -> v.getChannel().writeAndFlush(message.copy()));
        message.release();
    }

    /**
     * 批量操作
     *
     * @param consumer 消费者
     */
    public void batchOperation(Consumer<Peer> consumer) {
        peerList.stream()
                .filter(v -> v.getChannel() != null)
                .filter(v -> v.getChannel().isActive())
                .forEach(consumer);
    }

    /**
     *
     */
    protected PeersConnectionManager(Task task, TcpConnectionManager tcpConnectionManager) {
        this.task = task;
        this.tcpConnectionManager = tcpConnectionManager;

    }

    public void start() {

    }

    public void stop() {
        peerList.forEach(v -> v.getChannel().close());
    }

    /**
     * 连接 peer
     */
    public void connectToPeer(Peer peer) {
        if (peer.getChannel() != null && peer.getChannel().isActive()) {
            return;
        }

        tcpConnectionManager.getConnectBootstrap().connect(peer.getIp(), peer.getPort())
                .addListener((ChannelFuture future) -> {
                    if (future.isSuccess()) {
                        //初始化会话
                        PeerSessionManager.initSession(future.channel(), peer);
                        this.peerList.add(peer);
                        task.emitEvent(new PeerTcpConnectedEvent(peer, task));
                        log.info("成功连接到peer: {}", peer);
                    } else {
                        log.info("连接peer失败: {}, 原因: {}", peer, future.cause().getMessage());
                    }
                });
    }
}
