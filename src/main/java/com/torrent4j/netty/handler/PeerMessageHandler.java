//package com.torrent4j.netty.handler;
//
//import com.torrent4j.dht.model.Peer;
//import com.torrent4j.dht.model.PeerSessionManager;
//import com.torrent4j.model.message.TorrentMessage;
//import io.netty.buffer.ByteBuf;
//import io.netty.channel.ChannelHandlerContext;
//import io.netty.channel.SimpleChannelInboundHandler;
//import lombok.extern.slf4j.Slf4j;
//
//
/// **
// * 消息处理 <br>
// * 基础握手（BEP-3） ->扩展握手（协商 ut_metadata）→ 发送「Interested 消息→ 等待 P「Unchoke 消息」→ 检测是否需要发送Metadata 分片请求 → Peer 响应数据
// * <a href="https://www.bittorrent.org/beps/bep_0003.html">参考资料</a>
// */
//@Slf4j
//public class PeerMessageHandler extends SimpleChannelInboundHandler<TorrentMessage> {
//
//
//    @Override
//    public void handlerAdded(ChannelHandlerContext ctx) throws Exception {
//        super.handlerAdded(ctx);
//    }
//
//
//    @Override
//    protected void channelRead0(ChannelHandlerContext ctx, TorrentMessage torrentMessage) {
//        Peer peer = PeerSessionManager.getPeer(ctx.channel());
//        log.info("收到torrentMessage:{}", torrentMessage);
//        //统一在peer中处理（utp也是
//        peer.onMessage(torrentMessage);
//    }
//
//    @Override
//    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
//        Peer peer = PeerSessionManager.getPeer(ctx.channel());
//        peer.onDisconnect();
//        super.channelInactive(ctx);
//    }
//
//
//
//    @Override
//    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
//        log.error("error is ", cause);
//        super.exceptionCaught(ctx, cause);
//    }
//}
