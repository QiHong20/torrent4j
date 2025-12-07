package com.torrent4j.manager;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.handler.PeerHandshakeHandler;
import com.torrent4j.handler.PeerMessageHandler;
import com.torrent4j.model.Task;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 节点连接管理器（任务的
 */
@Slf4j
public class PeersConnectionManager {
    private final Map<InetSocketAddress, Channel> peerConnections;
    //当前节点的PeerID（自身
    private final byte[] peerId;
    private final int port;

    private final TcpConnectionManager tcpConnectionManager;
    @Getter
    @Setter
    private Task task;

    /**
     *
     * @param peerId 自身端口
     * @param port   当前节点的PeerID（自身
     */
    public PeersConnectionManager(byte[] peerId, int port, TcpConnectionManager tcpConnectionManager) {
        this.peerId = peerId;
        this.port = port;
        this.peerConnections = new ConcurrentHashMap<>();
        this.tcpConnectionManager = tcpConnectionManager;

    }

    public void start() {

    }

    public void stop() {
        peerConnections.values().forEach(Channel::close);
    }

    /**
     * 连接 peer
     *
     * @param peer
     */
    public void connectToPeer(Peer peer) {
        tcpConnectionManager.getConnectBootstrap().connect(peer.getIp(), peer.getPort())
                .addListener((ChannelFuture future) -> {
                    if (future.isSuccess()) {
                        //初始化会话
                        PeerSessionManager.initSession(future.channel(), peer);
                        log.info("成功连接到peer: {}", peer);
                    } else {
                        log.info("连接peer失败: {}, 原因: {}", peer, future.cause().getMessage());
                    }
                });
    }
}
