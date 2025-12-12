package com.torrent4j.manager;

import com.torrent4j.netty.handler.PeerHandshakeHandler;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.traffic.GlobalTrafficShapingHandler;
import io.netty.util.HashedWheelTimer;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 节点连接管理器（总的
 */
@Slf4j
public class TcpConnectionManager {
    private final EventLoopGroup bossGroup;
    private final EventLoopGroup workerGroup;
    private final Map<InetSocketAddress, Channel> peerConnections;
    //当前节点的PeerID（自身
    private final byte[] peerId;
    private final int port;
    @Getter
    private final Bootstrap connectBootstrap = new Bootstrap();

    // 全局定时器（单例，用于速率检查）
    private final HashedWheelTimer TIMER = new HashedWheelTimer(100, TimeUnit.MILLISECONDS);

    // 初始全局上传限速：1MB/s（1024*1024 B/s），下载不限速（0）
    @Getter
    private final GlobalTrafficShapingHandler GLOBAL_TRAFFIC_HANDLER;

    /**
     *
     * @param peerId 自身端口
     * @param port   当前节点的PeerID（自身
     */
    public TcpConnectionManager(byte[] peerId, int port) {
        this.peerId = peerId;
        this.port = port;
        this.bossGroup = new NioEventLoopGroup(1);
        this.workerGroup = new NioEventLoopGroup();
        this.peerConnections = new ConcurrentHashMap<>();
        GLOBAL_TRAFFIC_HANDLER = new GlobalTrafficShapingHandler(bossGroup, 1024 * 1024, 0);
//        GLOBAL_TRAFFIC_HANDLER.setWriteBurstSize(WRITE_BURST_SIZE);
        GLOBAL_TRAFFIC_HANDLER.trafficCounter().start();

    }

    public void start() {
        // 1. 启动服务器监听peer连接
        this.startServer();

        // 2. 启动客户端连接peer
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
                        ch.pipeline()
                                .addLast(GLOBAL_TRAFFIC_HANDLER)
                                .addLast(
                                        new PeerHandshakeHandler(peerId, true, TcpConnectionManager.this)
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
                        ch.pipeline()
                                .addLast(GLOBAL_TRAFFIC_HANDLER)
                                .addLast(
                                        new PeerHandshakeHandler(peerId, false, TcpConnectionManager.this)
//                                ,new PeerMessageHandler()
                        );
                    }
                })
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .option(ChannelOption.SO_KEEPALIVE, true);


    }


}
