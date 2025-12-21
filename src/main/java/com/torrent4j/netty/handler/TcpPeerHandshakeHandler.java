package com.torrent4j.netty.handler;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.server.TcpServer;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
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
public class TcpPeerHandshakeHandler extends ChannelInboundHandlerAdapter {

    @Getter
    private final TcpServer tcpServer;


    public TcpPeerHandshakeHandler(TcpServer tcpServer) {
        this.tcpServer = tcpServer;
    }

    /**
     * 建立连接后立即出发
     */
    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        super.channelActive(ctx);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (tcpServer.getTaskManager().getConnectionMode() == ConnectionMode.UTP) {
            ctx.close();
            return;
        }

        ByteBuf buf = (ByteBuf) msg;

        if (buf.readableBytes() >= 68) {
            //通过任务管理器来接收握手消息并初始化peer对象
//            tcpServer.getTaskManager().onHandshakeMessage(ctx.channel(), NetUtils.getIp(ctx), NetUtils.getPort(ctx), buf);
            Peer peer = tcpServer.getTaskManager().onMessage(ctx.channel(), NetUtils.getIp(ctx), NetUtils.getPort(ctx), buf);
            //torrent 握手完成
            if (peer != null) {

                this.toMessageHandler(ctx, peer, buf);
            }
        } else {
            // 数据不完整，等待更多数据
            buf.resetReaderIndex();
        }

    }

    private void toMessageHandler(ChannelHandlerContext ctx, Peer peer, ByteBuf buf) {

        //确认会话是否加密，
        if (peer.getPeerMessageEncryption() == null) {
            ctx.pipeline().addLast(

                    //TODO 添加RC4 解密器
                new LengthFieldBasedFrameDecoder(Integer.MAX_VALUE, 0, 4, 0, 0, true),
                    new PeerMessageHandler()
            );
        } else {

        }
        if (peer.getPeerMessageEncryption() != null) {
            //TODO 特殊逻辑，下面的数据也解密
            byte[] restData = new byte[buf.readableBytes()];
            buf.readBytes(restData);
            restData = peer.getPeerMessageEncryption().decrypt(restData);
            log.info("rest data is {}", ByteUtils.bytes2HexString(restData));
            ctx.fireChannelRead(Unpooled.wrappedBuffer(restData));

        } else {
            ctx.fireChannelRead(buf);
        }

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
