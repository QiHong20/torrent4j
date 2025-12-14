package com.torrent4j.utp.model;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.server.message.PeerMessage;
import com.torrent4j.server.message.UtpMessage;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.socket.DatagramPacket;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * utp 连接管理
 */
@Slf4j
public class UtpConnection {


    /**
     * 连接状态
     */
    public enum State {
        /**
         * 未连接
         */
        CONNECTING,
        /**
         * 发送syn
         */
        CS_SYN_SENT,
        /**
         * 接收syn
         */
        CS_SYN_RECV,
        /**
         * 已连接
         */
        CS_CONNECTED
    }

    /**
     * 连接id 16bit
     */
    @Getter
    private short connectionId;

    private String ip;
    private int port;

    private volatile State state = State.CONNECTING;

    private volatile short expectedSeqNr = 0; // 期望接收的下一个序列号
    private volatile long lastActivityTime = System.currentTimeMillis(); // 最后活动时间


    // 序列号管理
    private AtomicInteger nextSeqNr = new AtomicInteger(1);       // 下一个要发送的序列号（初始随机）
    private AtomicInteger nextAckNr = new AtomicInteger();       // 下一个要确认的对方序列号（=已接收的最大 seqNr + 1）

    /**
     * 缓存的发送数据包（用于重发
     */
    private final Map<Short, UtpPacket> cacheSendUtpPacket = new ConcurrentHashMap<>(); // seqNr → 数据
    /**
     * 缓存的接受数据包（用于拼接
     */
    private final Map<Short, UtpPacket> cacheReceivedUtpPacket = new ConcurrentHashMap<>(); // seqNr → 数据

    private long rtt = 100;      // 往返时间（默认 100ms，动态调整）
    private long rto = 300;      // 重传超时时间（默认 3*RTT）

    // 流量控制
    private static final int DEFAULT_WINDOW_SIZE = 65535; // 默认接收窗口大小（64KB）
    private int sendWindowSize = DEFAULT_WINDOW_SIZE;
    private int recvWindowSize = DEFAULT_WINDOW_SIZE;


    private Peer peer;

    // 数据重组缓存（如果业务数据被 UTP 分片，需缓存分片数据）
    // 简化版：假设业务数据不分片，直接透传；如需分片重组，可扩展为 Map<Short, ByteBuf> 缓存分片
    public UtpConnection(short connectionId, String ip, int port) {
        this.connectionId = connectionId;
        this.ip = ip;
        this.port = port;
    }

    /**
     * 检测是否发送数据
     */
    public synchronized void checkSendData() {
        for (Short seqNr : cacheSendUtpPacket.keySet()) {

        }

    }

    public void onMessage(UtpMessage msg) {
        UtpPacket packet = msg.getPacket();


        switch (packet.getType()) {
            // 终止
            case ST_FIN -> {
                peer.closeConnection();
            }
            case ST_DATA -> {


            }
            //收到State ,连接成功，开始发送Data数据
            case ST_STATE -> {
                this.checkSendData();


            }
            //收到syn，返回state
            case ST_SYN -> {
                state = State.CS_SYN_RECV;
                //发送ST_STATE 包
                UtpPacket utpPacket = new UtpPacket();
                utpPacket.setType(UtpPacket.PacketType.ST_STATE);
                utpPacket.setConnectionId(connectionId);
                utpPacket.setWndSize(DEFAULT_WINDOW_SIZE);
// TODO               utpPacket.setTimestampDifferenceMicroseconds();
                utpPacket.setSeqNr((short) 0);
                this.write(msg.getChannel(), utpPacket, ip, port);


            }
        }

    }

    /**
     * 发送消息 转换成utp packet ,缓存或者发送
     */
    public void write(PeerMessage peerMessage) {
        ByteBuf buf = peerMessage.getBuf();
        Peer peer = peerMessage.getPeer();
        checkInit(peer);

        UtpPacket utpPacket = new UtpPacket();

        //判断当前状态
        switch (state) {
            case CONNECTING -> {

                state = State.CS_SYN_SENT;
                utpPacket.setType(UtpPacket.PacketType.ST_SYN);
                utpPacket.setSeqNr((short) nextSeqNr.getAndIncrement());
                utpPacket.setConnectionId((this.getConnectionId()));
                utpPacket.setWndSize(DEFAULT_WINDOW_SIZE);
                this.write(peer.getTask().getTaskManager().getUdpServer().getChannel(), utpPacket, peer.getIp(), peer.getPort());

            }

        }
        utpPacket.setType(UtpPacket.PacketType.ST_DATA);
        utpPacket.setData(buf.array());
        utpPacket.setConnectionId(connectionId);

    }

    private void checkInit(Peer peer) {
        if (this.peer == null) {
            this.peer = peer;
        }

    }

    private void write(Channel channel, UtpPacket utpPacket, String ip, int port) {
        switch (utpPacket.getType()) {
            case ST_DATA -> {
                utpPacket.setConnectionId((short) (utpPacket.getConnectionId() + (short) 1));
            }
        }


        ByteBuf encode = utpPacket.encode();
        log.info("发送utp消息:{}", utpPacket);

        DatagramPacket packet = new DatagramPacket(encode, new InetSocketAddress(ip, port));
        channel.writeAndFlush(packet);
    }


//
//// TODO   // 发送包后添加到重传队列
////    public void addToRetransQueue(UtpPacket packet, Runnable retransTask) {
////        ScheduledFuture<?> future = UtpScheduler.schedule(retransTask, rto, TimeUnit.MILLISECONDS);
////        retransQueue.put(packet.getSeqNr(), new RetransmissionEntry(packet, future));
////    }
//
//    // 收到确认后移除重传队列
//    public void removeFromRetransQueue(int ackNr) {
//        RetransmissionEntry entry = retransQueue.remove(ackNr - 1); // ackNr = seqNr + 1
//        if (entry != null) {
//            entry.getFuture().cancel(false); // 取消重传任务
//        }
//    }
//
//    // 动态调整 RTT 和 RTO（基于 timestamp_diff）
//    public void updateRtt(long timestampDiff) {
//        this.rtt = (rtt * 7 + timestampDiff) / 8; // 指数移动平均
//        this.rto = rtt * 3; // RTO = 3*RTT（避免过早重传）
//    }
//

}
