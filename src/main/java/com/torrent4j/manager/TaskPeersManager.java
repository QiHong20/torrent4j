package com.torrent4j.manager;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PendingPeer;
import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.EncryptionMode;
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

    private TaskManager getTaskManager() {
        return task.getTaskManager();
    }

    /**
     * 主动 连接 一个节点 <br>
     */
    public void connectToPeer(PendingPeer pendingPeer) {
        Peer peer = peerMap.get(peerMapKey(pendingPeer.getIp(), pendingPeer.getPort()));
        //已连接或者TODO 黑名单
        if (peer != null) {
            if (!this.canConnectThisPeer(peer)) {
                return;
            }
        }
        //添加至 pendingPeer
        getTaskManager().addPendingPeer(pendingPeer);
        if (getTaskManager().getEncryptionMode() == EncryptionMode.ENCRYPTION_ONLY || getTaskManager().getEncryptionMode() == EncryptionMode.PLAINTEXT_ENCRYPTION) {
            pendingPeer.initEncryption();
        }

        switch (getTaskManager().getConnectionMode()) {
            case TCP -> {
                if (pendingPeer.getConnectionMode() != null) {
                    getTaskManager().removePendingPeer(pendingPeer);
                    return;
                }
                pendingPeer.setConnectionMode(ConnectionMode.TCP);
                //发起 tcp 连接
                this.tcpConnect(pendingPeer);
            }
            case UTP -> {
                if (pendingPeer.getConnectionMode() != null) {
                    getTaskManager().removePendingPeer(pendingPeer);
                    return;
                }
                pendingPeer.setConnectionMode(ConnectionMode.UTP);

                //发起 utp 连接
                this.utpConnect(pendingPeer);

            }

            case UTP_TCP -> {
                // tcp+UDP 混合模式
                //先尝试utp，然后再尝试tcp
                //已经是tcp_utp 则终止尝试
                if (pendingPeer.getConnectionMode() == ConnectionMode.UTP_TCP) {
                    getTaskManager().removePendingPeer(pendingPeer);
                    return;
                }
                //已经是utp 则尝试tcp
                else if (pendingPeer.getConnectionMode() == ConnectionMode.UTP) {
                    pendingPeer.setConnectionMode(ConnectionMode.UTP_TCP);
                    //发起tcp连接
                    this.tcpConnect(pendingPeer);
                }
                //初始化状态尝试utp
                else {
                    pendingPeer.setConnectionMode(ConnectionMode.UTP);
                    //发起utp连接
                    this.utpConnect(pendingPeer);
                }
            }
        }


    }

    private void utpConnect(PendingPeer pendingPeer) {
        Channel channel = getTaskManager().getUdpServer().getChannel();
        getTaskManager().sendHandshakeMessage(channel, pendingPeer, task.getTaskManager().getDhtManager().getNodeId());
    }

    private void tcpConnect(PendingPeer pendingPeer) {
        this.getTcpServer()
                .connect(pendingPeer.getIp(), pendingPeer.getPort())
                .addListener((ChannelFuture future) -> {
                    if (future.isSuccess()) {
                        //初始化会话
                        log.info("成功连接到peer: {},准备握手", pendingPeer);
                        //发送握手
                        getTaskManager().sendHandshakeMessage(future.channel(), pendingPeer, task.getTaskManager().getDhtManager().getNodeId());

                    } else {
                        task.getTaskManager().removePendingPeer(pendingPeer);
                        log.info("连接peer失败: {}, 原因: {},now PeerSize={}", pendingPeer, future.cause().getMessage(), peerMap.size());
                    }
                });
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
