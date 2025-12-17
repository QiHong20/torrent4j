package com.torrent4j.server;

import com.torrent4j.dht.DhtMessageHandler;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.utp.handler.UtpMessageHandler;
import com.torrent4j.utp.manager.UtpConnectionManager;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.nio.NioDatagramChannel;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class UdpServer {
    @Getter
    private MultiThreadIoEventLoopGroup group;

    private Bootstrap bootstrap;
    @Getter
    private Channel channel;

    //当前节点的PeerID（自身
    private final byte[] peerId;
    private final int port;

    @Getter
    private final TaskManager taskManager;
    @Getter
    private final UtpConnectionManager utpConnectionManager;

    public UdpServer(byte[] peerId, int port, TaskManager taskManager) {
        this.peerId = peerId;
        this.port = port;
        this.taskManager = taskManager;
        this.utpConnectionManager = new UtpConnectionManager(taskManager);
        // 1. 初始化 EventLoopGroup（线程池），Netty 自动管理线程
        group = new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory()); // 单线程组（UDP 接收无需多线程）

    }

    public void start() {
        // 1. 启动服务器监听peer连接
        this.startServer();

        // 2. 启动客户端连接peer
//TODO        this.startConnectClient();

    }

    public void startServer() {

        // 2. Bootstrap 配置 UDP 服务端
        bootstrap = new Bootstrap()
                .group(group)
                .channel(NioDatagramChannel.class) // UDP 通道类型
                .option(ChannelOption.SO_BROADCAST, true) // 支持广播
                .option(ChannelOption.SO_RCVBUF, 1024 * 1024) // 接收缓冲区 1MB
                .handler(new ChannelInitializer<NioDatagramChannel>() {
                    @Override
                    protected void initChannel(NioDatagramChannel ch) {
                        // 3. 配置 Pipeline（责任链模式），添加自定义处理器
                        ChannelPipeline pipeline = ch.pipeline();
                        pipeline
                                .addLast(taskManager.getGlobalTrafficShapingHandler())
                                // 添加数据decoder
                                .addLast(new UdpMessageDuplexHandler(taskManager))
                                // 添加UTP 协议处理器
                                .addLast(new UtpMessageHandler(taskManager))
                                //添加DHT 协议处理器
                                .addLast(new DhtMessageHandler(taskManager.getDhtManager()));
                    }
                });

        try {
            // 4. 绑定端口，启动服务
            ChannelFuture future = bootstrap.bind(port).sync();
            log.info("Netty DHT UDP 服务启动，监听端口：{}", port);
            this.channel = future.channel();
//                future.channel().closeFuture().sync(); // 阻塞直到通道关闭
            log.info("Netty UDP 发送通道初始化完成，绑定端口：{}", future.channel().localAddress());
        } catch (Exception e) {

        }
    }

}
