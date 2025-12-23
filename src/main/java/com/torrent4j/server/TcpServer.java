package com.torrent4j.server;

import com.torrent4j.manager.TaskManager;
import com.torrent4j.netty.handler.tcp.TcpMessageToByteConvertHandler;
import com.torrent4j.netty.handler.tcp.TcpPeerHandshakeHandler;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 节点连接管理器（总的
 */
@Slf4j
public class TcpServer {
    @Getter
    private final EventLoopGroup bossGroup;
    private final EventLoopGroup workerGroup;
    private final Map<InetSocketAddress, Channel> peerConnections;
    //当前节点的PeerID（自身
    private final byte[] peerId;
    private final int port;
    private final Bootstrap connectBootstrap = new Bootstrap();

    @Getter
    private final TaskManager taskManager;


    /**
     *
     * @param peerId      自身端口
     * @param port        当前节点的PeerID（自身
     * @param taskManager
     */
    public TcpServer(byte[] peerId, int port, TaskManager taskManager) {
        this.peerId = peerId;
        this.port = port;
        this.taskManager = taskManager;
        this.bossGroup = new NioEventLoopGroup(1);
        this.workerGroup = new NioEventLoopGroup();
        this.peerConnections = new ConcurrentHashMap<>();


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
                                //流量控制器
                                .addLast(taskManager.getGlobalTrafficShapingHandler())
                                // out
                                .addLast(new TcpMessageToByteConvertHandler())
                                //握手处理
                                .addLast(new TcpPeerHandshakeHandler(TcpServer.this));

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
                                //流量控制器
                                .addLast(taskManager.getGlobalTrafficShapingHandler())

                                .addLast(new TcpMessageToByteConvertHandler())
                                //握手处理
                                .addLast(new TcpPeerHandshakeHandler(TcpServer.this));
                    }
                })
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .option(ChannelOption.SO_KEEPALIVE, true);


    }


    public ChannelFuture connect(String ip, Integer port) {
        return connectBootstrap.connect(ip, port);
    }
}
