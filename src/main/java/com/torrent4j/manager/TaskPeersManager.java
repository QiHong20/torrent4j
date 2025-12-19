package com.torrent4j.manager;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PendingPeer;
import com.torrent4j.server.TcpServer;
import com.torrent4j.server.UdpServer;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 任务的节点连接管理器
 */
@Slf4j
public class TaskPeersManager {

    @Getter
    private final Task task;

    /**
     * ip:port => peer
     */
    private final Map<String, Peer> peerMap = new ConcurrentHashMap<>();

    protected TaskPeersManager(Task task) {
        this.task = task;
    }


    /**
     * 广播消息
     *
     * @param message   消息
     * @param predicate 筛选条件
     */
    public void broadcastMessage(ByteBuf message, Predicate<Peer> predicate) {
        peerMap.values().stream()
                .filter(predicate)
                .filter(Peer::isConnecting)
                .forEach(v -> v.writeAndFlush(message.copy()));
        message.release();
    }

    /**
     * 批量操作
     *
     * @param consumer 消费者
     */
    public void batchOperation(Consumer<Peer> consumer) {
        peerMap.values().stream()
                .filter(Peer::isConnecting)
                .forEach(consumer);
    }


    /**
     * 主动 连接 一个节点 <br>
     */
    public void connectToPeer(PendingPeer pendingPeer) {
        Peer peer = peerMap.get(peerMapKey(pendingPeer.getIp(), pendingPeer.getPort()));
        if (peer != null) {
            if (!this.canConnectThisPeer(peer)) {
                return;
            }
        }
//        task.addPeer(finalPeer);

        task.getTaskManager().addPendingPeer(pendingPeer);
        switch (task.getTaskManager().getConnectionMode()) {
            case TCP -> {
                //发起tcp连接
                this.getTcpServer()
                        .connect(pendingPeer.getIp(), pendingPeer.getPort())
                        .addListener((ChannelFuture future) -> {
                            if (future.isSuccess()) {
                                //初始化会话
                                log.info("成功连接到peer: {}", pendingPeer);
                                //发送握手
                                task.getTaskManager().sendHandshakeMessage(future.channel(), pendingPeer.getFileNodeId(), task.getTaskManager().getDhtManager().getNodeId(), pendingPeer.getIp(), pendingPeer.getPort());

                            } else {
                                task.getTaskManager().removePendingPeer(pendingPeer);
                                log.info("连接peer失败: {}, 原因: {},now PeerSize={}", pendingPeer, future.cause().getMessage(), peerMap.size());
                            }
                        });
            }
            case UTP -> {
                //初始化会话
                TaskManager taskManager = task.getTaskManager();
                Channel channel = taskManager.getUdpServer().getChannel();

                task.getTaskManager().sendHandshakeMessage(channel, pendingPeer.getFileNodeId(), task.getTaskManager().getDhtManager().getNodeId(), pendingPeer.getIp(), pendingPeer.getPort());

            }

            case TCP_UTP -> {
                //TODO tcp+UDP 混合模式
                //先尝试utp，然后再尝试tcp

            }
        }


    }


    /**
     * 判断是否能连这个peer
     */
    private boolean canConnectThisPeer(Peer peer) {
        if (peer.isConnecting()) {
            return false;
        }
        return true;
        //TODO 判断连接几次了。超时后需要延长连接间隔
    }

    protected void addPeer(Peer peer) {
        this.peerMap.put(peerMapKey(peer), peer);
    }

    public void pause() {
        peerMap.values().forEach(Peer::pause);
    }


    public void stop() {
        peerMap.values().forEach(Peer::closeConnection);
    }

    public void resume() {
        peerMap.values().forEach(Peer::resume);
    }


    private TcpServer getTcpServer() {
        return task.getTaskManager().getTcpServer();
    }

    private UdpServer getUdpServer() {
        return task.getTaskManager().getUdpServer();
    }

    private String peerMapKey(String ip, int port) {
        return ip + ":" + port;
    }

    private String peerMapKey(Peer peer) {
        return peerMapKey(peer.getIp(), peer.getPort());
    }


    public Peer getPeer(String ip, int port) {
        return peerMap.get(peerMapKey(ip, port));
    }
}
