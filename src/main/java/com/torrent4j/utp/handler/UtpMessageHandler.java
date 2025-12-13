package com.torrent4j.utp.handler;

import com.torrent4j.manager.TaskManager;
import com.torrent4j.server.message.UtpMessage;
import com.torrent4j.utp.model.UtpConnection;
import com.torrent4j.utp.model.UtpPacket;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.Getter;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 符合 BEP-29 规范的 Netty UTP 编解码器
 */
public class UtpMessageHandler extends SimpleChannelInboundHandler<UtpMessage> {
    // 连接映射：(remoteAddr + connIdRecv) → UTP 连接（唯一标识）
    private final Map<String, UtpConnection> connMap = new ConcurrentHashMap<>();

    @Getter
    private final TaskManager taskManager;

    public UtpMessageHandler(TaskManager taskManager) {
        this.taskManager = taskManager;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, UtpMessage msg) throws Exception {

        UtpPacket packet = msg.getPacket();

        InetSocketAddress sender = msg.getSender();


    }

    // 构建连接唯一键：远程地址 + 接收 conn_id
    private String buildConnKey(InetSocketAddress remoteAddr, short connIdRecv) {
        return remoteAddr.getHostString() + ":" + remoteAddr.getPort() + ":" + connIdRecv;
    }

//    // ====================== 编码：UtpPacket → Netty DatagramPacket ======================
//    @Override
//    public void write(ChannelHandlerContext ctx, Object msg, UtpMessage promise) throws Exception {
//        if (!(msg instanceof UtpPacket packet)) {
//            super.write(ctx, msg, promise);
//            return;
//        }
//
//        // 1. 获取连接，设置发送用 conn_id
//        UtpConnection conn = getConnection(ctx, packet);
//        packet.setConnectionId(conn.getConnIdSend());
//
//        // 2. 设置时间戳（微秒级，符合 BEP-29）
//        if (packet.getTimestampMicro() == 0) {
//            packet.setTimestampMicro(System.nanoTime() / 1000); // 纳秒转微秒
//        }
//
//        // 3. 序列化 UTP 包为字节数组
//        byte[] utpData = packet.serialize();
//
//        // 4. 封装为 UDP 包发送
//        DatagramPacket datagram = new DatagramPacket(
//                ctx.alloc().wrappedBuffer(utpData),
//                conn.getRemoteAddr()
//        );
//
//        ctx.writeAndFlush(datagram, promise);
//    }

    // ====================== 解码：DatagramPacket → UtpPacket ======================
//    @Override
//    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
//        if (!(msg instanceof DatagramPacket datagram)) {
//            super.channelRead(ctx, msg);
//            return;
//        }
//
//        InetSocketAddress remoteAddr = datagram.sender();
//        InetSocketAddress localAddr = (InetSocketAddress) ctx.channel().localAddress();
//        ByteBuf buf = datagram.content();
//        byte[] data = new byte[buf.readableBytes()];
//        buf.readBytes(data);
//
//        // 1. 反序列化 UTP 包
//        UtpPacket packet = UtpPacket.deserialize(data);
//        short connId = packet.getConnectionId();
//
//        // 2. 处理 ST_SYN 包（新建连接）
//        if (packet.getType() == UtpPacket.PacketType.ST_SYN) {
//            String connKey = buildConnKey(remoteAddr, connId);
//            UtpConnection conn = UtpConnection.fromSyn(localAddr, remoteAddr, connId);
//            connMap.put(connKey, conn);
//
//            // 回复 ST_STATE 包（ACK，无 payload）
//            UtpPacket ackPacket = new UtpPacket();
//            ackPacket.setType(UtpPacket.PacketType.ST_STATE);
//            ackPacket.setAckNr(packet.getSeqNr());
//            ackPacket.setWndSize(conn.getMaxWindow());
//            ctx.writeAndFlush(ackPacket);
//            ctx.fireChannelRead(conn); // 通知业务层有新连接
//            return;
//        }
//
//        // 3. 处理已建立连接的包
//        String connKey = buildConnKey(remoteAddr, connId);
//        UtpConnection conn = connMap.get(connKey);
//        if (conn == null) {
//            return; // 未知连接，丢弃
//        }
//
//        // 4. 更新确认号和 RTT
//        conn.setAckNr(packet.getSeqNr());
//        long rtt = System.nanoTime() / 1000 - packet.getTimestampMicro();
//        conn.updateTimeout(rtt);
//
//        // 5. 处理包类型
//        switch (packet.getType()) {
//            case ST_STATE -> conn.setState(UtpConnection.State.CS_CONNECTED);
//            case ST_FIN -> connMap.remove(connKey);
//            case ST_RESET -> connMap.remove(connKey);
//            default -> {
//            }
//        }
//
//        // 6. 向上游传递 UTP 包
//        ctx.fireChannelRead(packet);
//    }


//    // 获取或创建连接
//    private UtpConnection getConnection(ChannelHandlerContext ctx, UtpPacket packet) {
//        InetSocketAddress localAddr = (InetSocketAddress) ctx.channel().localAddress();
//        InetSocketAddress remoteAddr = (InetSocketAddress) ctx.channel().remoteAddress();
//        String connKey = buildConnKey(remoteAddr, packet.getConnectionId());
//        return connMap.computeIfAbsent(connKey, k -> new UtpConnection(localAddr, remoteAddr));
//    }
}