package com.torrent4j.utp.model;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * utp 连接管理
 */
public class UtpConnection {
    // 连接状态
    public enum State {CONNECTING, ESTABLISHED, CLOSING, CLOSED}

    /**
     * 连接id 16bit
     */
    private short connectionId;
    private final InetSocketAddress remoteAddr; // 远程地址

    private volatile State state = State.CONNECTING;

    private volatile short expectedSeqNr = 0; // 期望接收的下一个序列号
    private volatile long lastActivityTime = System.currentTimeMillis(); // 最后活动时间


    // 序列号管理
    private int nextSeqNr;       // 下一个要发送的序列号（初始随机）
    private int nextAckNr;       // 下一个要确认的对方序列号（=已接收的最大 seqNr + 1）

    /**
     * 缓存的发送数据包（用于重发
     */
    private final Map<Short, UtpPacket> cacheSendUtpPacket = new ConcurrentHashMap<>(); // seqNr → 数据
    /**
     * 缓存的接受数据包（用于发送
     */
    private final Map<Short, UtpPacket> cacheReceivedUtpPacket = new ConcurrentHashMap<>(); // seqNr → 数据

    private long rtt = 100;      // 往返时间（默认 100ms，动态调整）
    private long rto = 300;      // 重传超时时间（默认 3*RTT）

    // 流量控制
    private static final int DEFAULT_WINDOW_SIZE = 65535; // 默认接收窗口大小（64KB）
    private int sendWindowSize = DEFAULT_WINDOW_SIZE;   // 发送窗口（对方告知的可用窗口）
    private int recvWindowSize = DEFAULT_WINDOW_SIZE;   // 接收窗口（本地可用窗口）

    // 数据重组缓存（如果业务数据被 UTP 分片，需缓存分片数据）
    // 简化版：假设业务数据不分片，直接透传；如需分片重组，可扩展为 Map<Short, ByteBuf> 缓存分片
    public UtpConnection(short connectionId, InetSocketAddress remoteAddr) {
        this.connectionId = connectionId;
        this.remoteAddr = remoteAddr;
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
