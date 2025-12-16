package com.torrent4j.netty.handler;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.server.TcpServer;
import com.torrent4j.utils.NetUtils;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * 握手处理 <br>
 * <a href="https://www.bittorrent.org/beps/bep_0003.html">参考资料</a>
 */
@Slf4j
public class PeerHandshakeHandler extends ChannelInboundHandlerAdapter {

    @Getter
    private final TcpServer tcpServer;


    public PeerHandshakeHandler(TcpServer tcpServer) {
        this.tcpServer = tcpServer;
    }

    /**
     * 建立连接后立即出发
     */
    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {


        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        //如果peer不为空并且peer的fileNodeId不为空
        if (peer != null && peer.getFileNodeId() != null) {
            //初始化peer
            peer.sendHandshakeMessage();
        }
        super.channelActive(ctx);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        ByteBuf buf = (ByteBuf) msg;
        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        if (buf.readableBytes() >= 68) {
            // 处理握手消息
            if (peer != null) {
                peer.onHandshakeMessage(buf);
            } else {
                //通过任务管理器来接收握手消息并初始化peer对象
                tcpServer.getTaskManager().onHandshakeMessage(ctx.channel(), NetUtils.getIp(ctx), NetUtils.getPort(ctx), buf);
            }
            this.toMessageHandler(ctx, buf);
        } else {
            // 数据不完整，等待更多数据
            buf.resetReaderIndex();
        }

    }

    private void toMessageHandler(ChannelHandlerContext ctx, ByteBuf buf) {

        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        ctx.pipeline().addLast(
                new LengthFieldBasedFrameDecoder(Integer.MAX_VALUE, 0, 4, 0, 0, true),
                new PeerMessageHandler()
        );
        ctx.fireChannelRead(buf);
        // 握手完成后，移除自己从pipeline
        ctx.pipeline().remove(this);
    }


    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("握手处理器异常: {}", cause);
        ctx.close();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        log.info("连接关闭: {}", ctx.channel().remoteAddress());
        super.channelInactive(ctx);
    }
}
