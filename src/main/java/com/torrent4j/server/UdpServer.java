package com.torrent4j.server;

import com.torrent4j.contants.LsdConstants;
import com.torrent4j.dht.DhtMessageHandler;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.enums.PeerSource;
import com.torrent4j.manager.Task;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.PendingPeer;
import com.torrent4j.netty.handler.udp.UtpMessageHandler;
import com.torrent4j.utils.ByteUtils;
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

import java.net.InetAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
            Bootstrap bootstrap = new Bootstrap();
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
            log.info("LSD单通道启动成功（发送+监听），绑定端口：" + LsdConstants.LSD_MULTICAST_PORT);
            // 启动定时广播任务
            scheduler.scheduleAtFixedRate(this::sendAnnounce, 0, LsdConstants.ANNOUNCE_INTERVAL, TimeUnit.MILLISECONDS);

        } catch (Exception e) {
            log.error("error is ", e);
        }

    }


    /**
     * 发送LSD广播消息
     */
    private void sendAnnounce() {
        if (!taskManager.getTaskManagerConfig().isEnableLsd()) {
            return;
        }
        List<String> infoHashHexList = taskManager.getRunningInfoHashHexList();
        if (channel == null || !channel.isActive() || infoHashHexList.isEmpty()) {
            return;
        }
        infoHashHexList.forEach(this::sendAnnounce);

    }

    public void sendAnnounce(String infoHashHex) {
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

    /**
     * LSD消息处理器：解析收到的广播消息
     */
    private static class LsdMessageHandler extends SimpleChannelInboundHandler<DatagramPacket> {
        // 自己的cookie（过滤自己发送的广播）
        private final String selfCookie;
        private final TaskManager taskManager;

        public LsdMessageHandler(TaskManager taskManager, String selfCookie) {
            this.selfCookie = selfCookie;
            this.taskManager = taskManager;
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket packet) {
            try {
                // 1. 提取消息内容和发送方信息
                String msg = packet.content().toString(CharsetUtil.UTF_8);
                InetAddress senderIp = packet.sender().getAddress();
                int senderPort = packet.sender().getPort();
                if (!taskManager.getTaskManagerConfig().isEnableLsd()) {
                    return;
                }

//                log.debug("\n收到LSD广播，发送方：{}:{}", senderIp, senderPort);
//                log.debug("广播内容：\n{}", msg);

                // 2. 解析LSD消息（按HTTP头格式解析）
                Map<String, String> headers = parseLsdHeaders(msg);

                // 3. 过滤自己发送的广播（通过cookie）
                String cookie = headers.get("cookie");
                if (selfCookie.equals(cookie)) {
                    //过滤自己发送的LSD广播
                    return;
                }

                // 4. 提取关键信息（BEP-14核心字段）
                String btPortStr = headers.get("Port");
                String[] infoHashes = headers.get("Infohash").split(";"); // 多个infohash用;分隔

                if (btPortStr == null || infoHashes == null) {
                    log.debug("LSD消息格式错误，忽略");
                    return;
                }

                int btPort = Integer.parseInt(btPortStr);

                // 5. 业务处理：发现了局域网内的Peer，可尝试建立BT连接
                if (taskManager.printLsdLog()) {
                    log.debug("发现局域网Peer：");
                    log.debug("  IP：{}", senderIp);
                    log.debug("  BT端口：{}", btPort);
                    log.debug("  种子Infohash：{}", String.join(",", infoHashes));
                }
                // 添加BT连接处理逻辑
                Task task = taskManager.getTask(infoHashes[0]);
                if (task != null && task.isRunning()) {
                    task.connectToPeer(new PendingPeer(ConnectionRole.CLIENT, PeerSource.LSD, ByteUtils.hex2Bytes(infoHashes[0]), senderIp.getHostAddress(), btPort));
                }

            } catch (Exception e) {
                log.error("解析LSD消息失败：{}", e.getMessage());
            }
        }

        /**
         * 解析LSD消息的HTTP头（处理多个Infohash的情况）
         */
        private Map<String, String> parseLsdHeaders(String msg) {
            Map<String, String> headers = new HashMap<>();
            String[] lines = msg.split("\r\n");

            // 跳过第一行（BT-SEARCH * HTTP/1.1），遍历所有头行
            for (int i = 1; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.isEmpty()) {
                    break; // 空行表示头结束
                }

                int colonIndex = line.indexOf(":");
                if (colonIndex == -1) {
                    continue;
                }

                String key = line.substring(0, colonIndex).trim();
                String value = line.substring(colonIndex + 1).trim();

                // 处理多个Infohash：用;拼接
                if ("Infohash".equalsIgnoreCase(key)) {
                    String existing = headers.get(key);
                    if (existing == null) {
                        headers.put(key, value);
                    } else {
                        headers.put(key, existing + ";" + value);
                    }
                } else {
                    headers.put(key, value);
                }
            }
            return headers;
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            System.err.println("LSD监听异常：" + cause.getMessage());
        }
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
                                .addLast(new DhtMessageHandler(taskManager, taskManager.getDhtManager()));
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
