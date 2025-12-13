package com.torrent4j.netty.handler;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PeerSessionManager;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.utils.PeerMessageEncode;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.util.concurrent.ScheduledFuture;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 消息处理 <br>
 * 基础握手（BEP-3） ->扩展握手（协商 ut_metadata）→ 发送「Interested 消息→ 等待 P「Unchoke 消息」→ 检测是否需要发送Metadata 分片请求 → Peer 响应数据
 * 参考资料 https://www.bittorrent.org/beps/bep_0003.html
 */
@Slf4j
public class PeerMessageHandler extends SimpleChannelInboundHandler<ByteBuf> {



    @Override
    public void handlerAdded(ChannelHandlerContext ctx) throws Exception {
        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        peer.sendInitMessage();
        ctx.flush();
        super.handlerAdded(ctx);
    }


    @Override
    protected void channelRead0(ChannelHandlerContext ctx, ByteBuf buf) {
        // 处理消息 消息从4字节开始
        //All later integers sent in the protocol are encoded as four bytes big-endian.
        //https://www.bittorrent.org/beps/bep_0003.html
        while (buf.readableBytes() >= 4) {
            buf.markReaderIndex();
            // 读取消息长度
            int length = buf.readInt();

            if (length == 0) {
                // Keep-alive消息，忽略
                PeerSessionManager.getPeer(ctx.channel()).setLifeTime(System.currentTimeMillis());
                log.debug("收到peer:{} keep-alive消息", PeerSessionManager.getPeer(ctx.channel()).getIp());
                continue;
            }

            if (buf.readableBytes() < length) {
                // 数据不完整，重置并等待更多数据
                buf.resetReaderIndex();
                log.debug("复位后 buf 引用计数: {}", buf.refCnt()); // 打印计数
                break;
            }

            // 读取消息类型
            byte messageType = buf.readByte();
            byte[] payload = null;

            if (length > 1) {
                payload = new byte[length - 1];
                buf.readBytes(payload);
            }

            this.handleMessage(ctx, messageType, payload);
        }
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        peer.onDisconnect();
        super.channelInactive(ctx);
    }
    /**
     * 处理消息
     *
     * @param ctx
     * @param messageType
     * @param payload
     */
    private void handleMessage(ChannelHandlerContext ctx, byte messageType, byte[] payload) {
        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        //统一在peer中处理（utp也是
        peer.onMessage(messageType, payload);
    }
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("error is ", cause);
        super.exceptionCaught(ctx, cause);
    }
}
