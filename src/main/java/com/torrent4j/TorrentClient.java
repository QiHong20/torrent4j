package com.torrent4j;

import com.torrent4j.handler.PeerHandshakeHandler;
import com.torrent4j.handler.PeerMessageHandler;
import com.torrent4j.handler.TrackerHandler;
import com.torrent4j.manager.TorrentConfig;
import com.torrent4j.model.Metainfo;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
public class TorrentClient {
    private final EventLoopGroup bossGroup;
    private final EventLoopGroup workerGroup;
    private final Metainfo metainfo;
    private final Map<InetSocketAddress, Channel> peerConnections;

    public TorrentClient(File torrentFile) throws IOException {
        this.bossGroup = new NioEventLoopGroup(1);
        this.workerGroup = new NioEventLoopGroup();
        this.metainfo = new Metainfo(torrentFile);
        this.peerConnections = new ConcurrentHashMap<>();
    }

    public void start() throws InterruptedException {
        // 1. 启动服务器监听peer连接
        this.startServer();

        // 2. 连接Tracker获取peer列表
        List<InetSocketAddress> peers = this.connectToTracker();

        // 3. 连接peers
        this.connectToPeers(peers);
//
//        System.out.println("Torrent客户端启动成功！");
//        System.out.println("下载文件: " + metainfo.getName());
//        System.out.println("文件大小: " + metainfo.getTotalLength() + " bytes");
    }

    private void startServer() throws InterruptedException {
        ServerBootstrap bootstrap = new ServerBootstrap();
        bootstrap.group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(
                                new PeerHandshakeHandler(metainfo)
                        );
                    }
                })
                .option(ChannelOption.SO_BACKLOG, 128)
                .childOption(ChannelOption.SO_KEEPALIVE, true);

        // 监听6881端口（BT标准端口）
        ChannelFuture future = bootstrap.bind( TorrentConfig.getPort()).sync();
        log.info("Peer服务器监听端口: "+ TorrentConfig.getPort());
    }

    private List<InetSocketAddress> connectToTracker() {
        TrackerHandler tracker = new TrackerHandler();
        return tracker.announce(metainfo);
    }

    private void connectToPeers(List<InetSocketAddress> peers) {
        Bootstrap bootstrap = new Bootstrap();
        bootstrap.group(workerGroup)
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(
                                new PeerHandshakeHandler(metainfo),
                                new PeerMessageHandler(metainfo)
                        );
                    }
                })
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .option(ChannelOption.SO_KEEPALIVE, true);

        for (InetSocketAddress peer : peers) {
            connectToPeer(bootstrap, peer);
        }
    }

    private void connectToPeer(Bootstrap bootstrap, InetSocketAddress peer) {
        bootstrap.connect(peer).addListener((ChannelFuture future) -> {
            if (future.isSuccess()) {
                System.out.println("成功连接到peer: " + peer);
                peerConnections.put(peer, future.channel());
            } else {
                System.out.println("连接peer失败: " + peer + ", 原因: " + future.cause().getMessage());
            }
        });
    }

    public void stop() {
        peerConnections.values().forEach(Channel::close);
        bossGroup.shutdownGracefully();
        workerGroup.shutdownGracefully();
    }

    public static void main(String[] args) {

        try {
            TorrentClient client = new TorrentClient(new File("D://test2.torrent"));
            client.start();
            // 添加关闭钩子
            Runtime.getRuntime().addShutdownHook(new Thread(client::stop));
        } catch (Exception e) {
            log.error("error is ", e);
        }
    }
}
