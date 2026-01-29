package com.torrent4j.server;

import com.torrent4j.contants.LsdConstants;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.netty.handler.udp.DhtMessageHandler;
import com.torrent4j.netty.handler.udp.LsdMessageHandler;
import com.torrent4j.netty.handler.udp.TrackerMessageHandler;
import com.torrent4j.netty.handler.udp.UtpMessageHandler;
import com.torrent4j.utils.NettyUtils;
import com.torrent4j.utp.manager.UtpConnectionManager;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.*;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.DatagramPacket;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.util.CharsetUtil;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
public class UdpServer {
    @Getter
    private MultiThreadIoEventLoopGroup group;

    private Bootstrap bootstrap;
    @Getter
    private Channel channel;


    private final int port;

    @Getter
    private final TaskManager taskManager;
    @Getter
    private final UtpConnectionManager utpConnectionManager;

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();


    public UdpServer(TaskManager taskManager) {
        this.port = taskManager.getPort();
        this.taskManager = taskManager;
        this.utpConnectionManager = new UtpConnectionManager(taskManager);
        // 1. 初始化 EventLoopGroup（线程池），Netty 自动管理线程
        group = new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory()); // 单线程组（UDP 接收无需多线程）

    }

    public void start() {
        //启动本地监听
        this.startLsdServer();
        // 1. 启动服务器监听peer连接
        this.startServer();


    }


    public void startLsdServer() {

        try {
            bootstrap = new Bootstrap();
            bootstrap.group(group)
                    .channel(NioDatagramChannel.class)
                    // 允许重用地址
                    .option(ChannelOption.SO_REUSEADDR, true)
                    // 启用广播
                    .option(ChannelOption.SO_BROADCAST, true)
                    // 设置组播TTL
                    .option(ChannelOption.IP_MULTICAST_TTL, LsdConstants.MULTICAST_TTL)
                    // 绑定组播端口
                    .localAddress(LsdConstants.LSD_MULTICAST_PORT)
                    .handler(new ChannelInitializer<NioDatagramChannel>() {
                        @Override
                        protected void initChannel(NioDatagramChannel ch) throws Exception {
                            ChannelPipeline pipeline = ch.pipeline();
                            // 添加自定义处理器解析LSD消息
                            pipeline.addLast(new LsdMessageHandler(taskManager, LsdConstants.cookie));

                            // 加入LSD组播组（关键：只有加入组才能收到组播包）
                            ch.joinGroup(LsdConstants.LSD_MULTICAST_ADDRESS,
                                    NettyUtils.getPreferredInterface()).sync();
                        }
                    });

            // 绑定端口并启动监听
            channel = bootstrap.bind().sync().channel();
            if (taskManager.printLsdLog()) {
                log.debug("LSD单通道启动成功（发送+监听），绑定端口：" + LsdConstants.LSD_MULTICAST_PORT);
            }
            // 启动定时广播任务
            scheduler.scheduleAtFixedRate(this::sendLsdMessage, 0, LsdConstants.ANNOUNCE_INTERVAL, TimeUnit.MILLISECONDS);

        } catch (Exception e) {
            log.error("error is ", e);
        }

    }


    /**
     * 发送LSD广播消息
     */
    private void sendLsdMessage() {

        List<String> infoHashHexList = taskManager.getRunningInfoHashHexList();
        if (channel == null || !channel.isActive() || infoHashHexList.isEmpty()) {
            return;
        }
        infoHashHexList.forEach(this::sendLsdMessage);

    }

    public void sendLsdMessage(String infoHashHex) {
        if (!taskManager.getTaskManagerConfig().isEnableLsd()) {
            return;
        }
        // 1. 构建符合BEP-14的消息
        StringBuilder msgBuilder = new StringBuilder();
        msgBuilder.append("BT-SEARCH * HTTP/1.1\r\n");
        msgBuilder.append("Host: ").append(LsdConstants.LSD_MULTICAST_IP).append(":").append(LsdConstants.LSD_MULTICAST_PORT).append("\r\n");
        msgBuilder.append("Port: ").append(taskManager.getPort()).append("\r\n");
        // 支持多个infohash
//        for (String ih : infoHashHexList) {
        msgBuilder.append("Infohash: ").append(infoHashHex).append("\r\n");
//        }
        msgBuilder.append("cookie: ").append(LsdConstants.cookie).append("\r\n");
        String announceMsg = msgBuilder.toString();

        // 2. 发送组播包
        DatagramPacket packet = new DatagramPacket(
                Unpooled.copiedBuffer(announceMsg, CharsetUtil.UTF_8),
                LsdConstants.LSD_MULTICAST_ADDRESS
        );

        channel.writeAndFlush(packet).addListener(future -> {
            if (future.isSuccess()) {
                if (taskManager.printLsdLog()) {
                    log.debug("[发送] LSD广播成功：{}", announceMsg);
                }
            } else {
                log.debug("[发送] LSD广播失败：{}", future.cause().getMessage());
            }
        });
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
                                .addLast(new TrackerMessageHandler(taskManager))
                                //添加DHT 协议处理器
                                .addLast(new DhtMessageHandler(taskManager, taskManager.getDhtManager()));
                    }
                });

        try {
            // 4. 绑定端口，启动服务
            ChannelFuture future = bootstrap.bind(port).sync();
            log.debug("Netty DHT UDP 服务启动，监听端口：{}", port);
            this.channel = future.channel();
//                future.channel().closeFuture().sync(); // 阻塞直到通道关闭
            log.debug("Netty UDP 发送通道初始化完成，绑定端口：{}", future.channel().localAddress());
        } catch (Exception e) {

        }
    }

    public void shutdown() {
        // 关闭netty事件循环组
        group.shutdownGracefully();
    }
}
