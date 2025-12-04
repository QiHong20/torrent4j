package com.torrent4j.manager;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.handler.PeerHandshakeHandler;
import com.torrent4j.handler.PeerMessageHandler;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 节点连接管理器
 */
@Slf4j
public class PeersConnectionManager {
    private final EventLoopGroup bossGroup;
    private final EventLoopGroup workerGroup;
    private final Map<InetSocketAddress, Channel> peerConnections;
    //当前节点的PeerID（自身
    private final byte[] peerId;
    private final int port;
    private final Bootstrap connectBootstrap = new Bootstrap();

    /**
     *
     * @param peerId 自身端口
     * @param port   当前节点的PeerID（自身
     */
    public PeersConnectionManager(byte[] peerId, int port) {
        this.peerId = peerId;
        this.port = port;
        this.bossGroup = new NioEventLoopGroup(1);
        this.workerGroup = new NioEventLoopGroup();
        this.peerConnections = new ConcurrentHashMap<>();

    }

    public void start() {
        // 1. 启动服务器监听peer连接
        this.startServer();

        this.startConnectClient();

    }

    public void stop() {
        peerConnections.values().forEach(Channel::close);
        bossGroup.shutdownGracefully();
        workerGroup.shutdownGracefully();
    }


    private void startServer() {
        ServerBootstrap bootstrap = new ServerBootstrap();
        bootstrap.group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(
                                new PeerHandshakeHandler(peerId)
                        );

                    }
                })
                .option(ChannelOption.SO_BACKLOG, 128)
                .childOption(ChannelOption.SO_KEEPALIVE, true);

        try {
            // 监听端口
            ChannelFuture future = bootstrap.bind(port).sync();
            log.info("Peer服务器监听端口: {}", port);
        } catch (Exception e) {
            log.error("Peer服务器启动失败", e);
        }
    }

    private void startConnectClient() {
        connectBootstrap.group(workerGroup)
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(
                                new PeerHandshakeHandler(peerId)
//                                ,new PeerMessageHandler()
                        );
                    }
                })
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .option(ChannelOption.SO_KEEPALIVE, true);


    }

    /**
     * 连接 peer
     *
     * @param peer
     */
    public void connectToPeer(Peer peer) {
        connectBootstrap.connect(peer.getIp(), peer.getPort())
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
