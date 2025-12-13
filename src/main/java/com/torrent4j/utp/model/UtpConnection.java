package com.torrent4j.utp.model;

import lombok.Data;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * utp 连接管理
 */
public class UtpConnection {
    // 连接状态
    public enum State {
        CLOSED, SYN_SENT, SYN_RECEIVED, ESTABLISHED, FIN_WAIT, CLOSING, TIME_WAIT
    }

    private final InetSocketAddress remoteAddr; // 远程地址（IP:Port）
    private final InetSocketAddress localAddr;  // 本地地址（IP:Port）
    private State state = State.CLOSED;         // 当前状态

    // 序列号管理
    private int nextSeqNr;       // 下一个要发送的序列号（初始随机）
    private int expectedAckNr;   // 期望收到的确认号（=已发送的最大 seqNr + 1）
    private int nextAckNr;       // 下一个要确认的对方序列号（=已接收的最大 seqNr + 1）

    // 重传管理
    private final Map<Short, RetransmissionEntry> retransQueue = new ConcurrentHashMap<>(); // seqNr → 重传条目
    private long rtt = 100;      // 往返时间（默认 100ms，动态调整）
    private long rto = 300;      // 重传超时时间（默认 3*RTT）

    // 流量控制
    private static final int DEFAULT_WINDOW_SIZE = 65535; // 默认接收窗口大小（64KB）
    private int sendWindowSize = DEFAULT_WINDOW_SIZE;   // 发送窗口（对方告知的可用窗口）
    private int recvWindowSize = DEFAULT_WINDOW_SIZE;   // 接收窗口（本地可用窗口）

    // 构造函数（初始化序列号）
    public UtpConnection(InetSocketAddress localAddr, InetSocketAddress remoteAddr) {
        this.localAddr = localAddr;
        this.remoteAddr = remoteAddr;
        this.nextSeqNr = (int) (Math.random() * Integer.MAX_VALUE); // 初始序列号随机
        this.expectedAckNr = nextSeqNr;
    }

// TODO   // 发送包后添加到重传队列
//    public void addToRetransQueue(UtpPacket packet, Runnable retransTask) {
//        ScheduledFuture<?> future = UtpScheduler.schedule(retransTask, rto, TimeUnit.MILLISECONDS);
//        retransQueue.put(packet.getSeqNr(), new RetransmissionEntry(packet, future));
//    }

    // 收到确认后移除重传队列
    public void removeFromRetransQueue(int ackNr) {
        RetransmissionEntry entry = retransQueue.remove(ackNr - 1); // ackNr = seqNr + 1
        if (entry != null) {
            entry.getFuture().cancel(false); // 取消重传任务
        }
    }

    // 动态调整 RTT 和 RTO（基于 timestamp_diff）
    public void updateRtt(long timestampDiff) {
        this.rtt = (rtt * 7 + timestampDiff) / 8; // 指数移动平均
        this.rto = rtt * 3; // RTO = 3*RTT（避免过早重传）
    }

    // 重传条目内部类
    @Data
    private static class RetransmissionEntry {
        private final UtpPacket packet;
        private final ScheduledFuture<?> future;
    }
}
