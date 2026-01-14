package com.torrent4j.netty.handler;

import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.Peer;
import com.torrent4j.model.PeerSessionManager;
import com.torrent4j.utils.NetUtils;
import com.torrent4j.utils.NettyUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufHolder;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.FileRegion;
import io.netty.channel.socket.DatagramPacket;
import io.netty.handler.traffic.GlobalTrafficShapingHandler;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.ScheduledExecutorService;

/**
 * 兼容udp和tcp的全局流量控制器
 */
@Slf4j
public class UdpTcpGlobalTrafficShapingHandler extends GlobalTrafficShapingHandler {
    private final TaskManager taskManager;

    public UdpTcpGlobalTrafficShapingHandler(TaskManager taskManager, ScheduledExecutorService executor, long writeLimit, long readLimit) {
        super(executor, writeLimit, readLimit);
        this.taskManager = taskManager;
    }


    /**
     * 计算消息的大小，用于流量控制。
     * 只计算piece消息的大小，其他消息返回-1(不限流)
     *
     * @param msg the msg for which the size should be calculated.
     */
    @Override
    protected long calculateSize(Object msg) {
        int size=0;
        if (msg instanceof DatagramPacket) {
            size = ((DatagramPacket) msg).content().readableBytes();
            if (size >= 1200) {
                return size;
            }
        }
        if (msg instanceof ByteBuf) {
            size = ((ByteBuf) msg).readableBytes();
        }
        if (msg instanceof ByteBufHolder) {
            size = ((ByteBufHolder) msg).content().readableBytes();
        }
        if (msg instanceof FileRegion) {
            return ((FileRegion) msg).count();
        }
        if (size > 16 * 1024) {
            return size;
        }
        return -1;
    }


    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        super.channelInactive(ctx);
        onDisconnect(ctx);
    }

    public void onDisconnect(ChannelHandlerContext ctx) {
        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        if (peer != null) {
            peer.onDisconnect();
            PeerSessionManager.clear(ctx.channel());
        }
        if (NettyUtils.isTcp(ctx.channel())) {
            String ip = NetUtils.getIp(ctx);
            int port = NetUtils.getPort(ctx);
            taskManager.removePendingPeer(ip, port);

        }

    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
//        super.exceptionCaught(ctx, cause);
        log.debug("UdpTcpGlobalTrafficShapingHandler error {}", cause.getMessage());
        onDisconnect(ctx);
    }
}
