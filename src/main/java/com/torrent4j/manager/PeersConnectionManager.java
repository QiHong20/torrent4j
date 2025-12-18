package com.torrent4j.manager;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.manager.taskevent.PeerTcpConnectedEvent;
import com.torrent4j.server.TcpServer;
import com.torrent4j.server.UdpServer;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelFuture;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 节点连接管理器（任务的
 */
@Slf4j
public class PeersConnectionManager {


    private final TcpServer tcpServer;

    private final UdpServer udpServer;

    @Getter
    private final Task task;


    private final Map<Integer, Peer> peerMap = new ConcurrentHashMap<>(); // 线程安全哈希表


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
     *
     */
    protected PeersConnectionManager(Task task, TcpServer tcpServer, UdpServer udpServer) {
        this.task = task;
        this.tcpServer = tcpServer;
        this.udpServer = udpServer;

    }

    public void start() {

    }



    /**
     * 连接 peer <br>
     * 判断是否要连接
     *
     */
    public void connectToPeer(Peer peer) {
        if (peer.isConnecting()) {
            return;
        }
        peer = checkOrExistedPeer(peer);
        if (!this.canConnectThisPeer(peer)) {
            return;
        }
        Peer finalPeer = peer;
        switch (task.getTaskManager().getConnectionMode()) {
            case 1 -> {

                tcpServer.getConnectBootstrap().connect(peer.getIp(), peer.getPort())
                        .addListener((ChannelFuture future) -> {
                            if (future.isSuccess()) {
                                //初始化会话
                                PeerSessionManager.initSession(future.channel(), finalPeer);
                                task.emitEvent(new PeerTcpConnectedEvent(finalPeer, task));
                                log.info("成功连接到peer: {}", finalPeer);
                            } else {
                                //TODO1
                                this.peerMap.remove(finalPeer.hashCode());
                                log.info("连接peer失败: {}, 原因: {},now PeerSize={}", finalPeer, future.cause().getMessage(), peerMap.size());
                            }
                        });
            }
            case 2 -> {

//                udpServer.getChannel().connect(peer.getIp(), peer.getPort())
//                        .addListener((ChannelFuture future) -> {
//                            if (future.isSuccess()) {
//                                //初始化会话
//                                PeerSessionManager.initSession(future.channel(), finalPeer);
//                                task.emitEvent(new PeerTcpConnectedEvent(finalPeer, task));
//                                log.info("成功连接到peer: {}", finalPeer);
//                            } else {
//
//                            }
//                        });
                //初始化会话
                peer.initSession(udpServer.getChannel());
                peer.sendHandshakeMessage();
            }

            case 3 -> {
                //TODO tcp+UDP 混合模式

            }


        }


    }

    /**
     * 检测是否已存在，已存在则返回已存在的peer
     */
    public Peer checkOrExistedPeer(Peer peer) {
        if (peerMap.containsKey(peer.hashCode())) {
            return peerMap.get(peer.hashCode());
        }
        return peer;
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
        this.peerMap.put(peer.hashCode(), peer);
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
}
