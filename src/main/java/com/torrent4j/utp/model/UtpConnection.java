package com.torrent4j.utp.model;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.TaskManager;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * utp 连接管理
 */
@Slf4j
public class UtpConnection {


    /**
     * 连接id 16bit
     */
    @Getter
    private short connectionId;

    private final String ip;
    private final int port;

    private volatile State state = State.CONNECTING;

    private volatile short expectedSeqNr = 0; // 期望接收的下一个序列号
    private volatile long lastActivityTime = System.currentTimeMillis(); // 最后活动时间


    /**
     * 下一个序列号
     */
    private Short nextSeqNr = 32763;       // 下一个要发送的序列号（初始随机）
    /**
     * 已经接收到的 来自peer序列号
     */
    private Short receiveAckNr = null;
    /**
     * 被peer ack 的序列号
     */
    private int ackedSeqNr = Integer.MIN_VALUE;
    private long lastResponseTime = System.currentTimeMillis();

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
    private static final int DEFAULT_WINDOW_SIZE = 1048576; // 默认接收窗口大小（64KB）
    private int sendWindowSize = DEFAULT_WINDOW_SIZE;
    private int recvWindowSize = DEFAULT_WINDOW_SIZE;

    private Integer timestampDifferenceMicroseconds = null;


    private final UtpBtFrameMessageDispatcher utpBtFrameMessageDispatcher;

    private Channel channel;

    private final TaskManager taskManager;


    private final ExecutorService messageCheck = Executors.newSingleThreadExecutor();


    @Getter
    private boolean isFinished = false;

    private long sentTime = 0;

    private UtpPacket synPacket;

    // 数据重组缓存（如果业务数据被 UTP 分片，需缓存分片数据）
    // 简化版：假设业务数据不分片，直接透传；如需分片重组，可扩展为 Map<Short, ByteBuf> 缓存分片
    public UtpConnection(short connectionId, String ip, int port, TaskManager taskManager) {
        this.connectionId = connectionId;
        this.ip = ip;
        this.port = port;
        this.taskManager = taskManager;
        this.utpBtFrameMessageDispatcher = new UtpBtFrameMessageDispatcher(taskManager, ip, port, this);
        messageCheck.submit(() -> {
            while (true) {
                if (isFinished) {
                    return;
                }
                if (state == State.CS_SYN_SENT) {
                    //
                    if (java.lang.System.currentTimeMillis() - sentTime > 20 * 1000) {
                        isFinished = true;
                    }
                }
                //一分钟未响应也断开连接
                if (System.currentTimeMillis() - lastResponseTime > 60 * 1000) {
                    isFinished = true;
                }

                try {
                    Thread.sleep(10000);

                    if (state == State.CS_SYN_SENT) {
                        write(synPacket);
                    }
                    else if (state == State.CS_CONNECTED) {
                        checkSendData();
                    }


                    //TODO 重发消息
                } catch (InterruptedException e) {

                }
            }
        });

    }

    /**
     * 检测是否发送数据
     */
    public synchronized void checkSendData() {
        //发送了 syn，但是没有返回 syn ack
        if (state == State.CS_SYN_SENT) {
            return;
        }


        for (Short seqNr : cacheSendUtpPacket.keySet()) {

            if (seqNr <= ackedSeqNr && !((ackedSeqNr - seqNr) >= 32768)) {
                continue;
            }
            //按照窗口大小发送
            UtpPacket utpPacket = cacheSendUtpPacket.get(seqNr);
            //已经发送过的重发的.或者没发过的需要计算剩余窗口
            if (utpPacket.getLastSendTime()>0L||canSendData(utpPacket.getData().length)) {
                //初始化ack值
                if (utpPacket.getAckNr() == null) {
                    if (receiveAckNr == null) {
                        throw new RuntimeException("异常，nextAckNr还未初始化");
                    }
                    utpPacket.setAckNr(receiveAckNr);
                }


                if (utpPacket.canSend()) {
                    if (utpPacket.getLastSendTime() > 0) {
                        log.info("重发数据包{}", utpPacket);
                    }
                    utpPacket.setLastSendTime(System.currentTimeMillis());
                    if (utpPacket.getTimestampDifferenceMicroseconds() == null) {
                        utpPacket.setTimestampDifferenceMicroseconds(this.timestampDifferenceMicroseconds);
                    }
                    if (utpPacket.getWndSize() == null) {
                        //TODO 获取窗口大小
                        utpPacket.setWndSize(this.sendWindowSize);
                    }
                    this.write(utpPacket);

                }

            }
        }

    }

    public static void main(String[] args) {
        System.out.printf(String.valueOf(0xffff));
    }

    private boolean canSendData(int length) {
        // 当前窗口是否还能发送
        long sum = cacheSendUtpPacket.values().stream()
                .filter(v -> v.getLastSendTime() > 0)
                .mapToLong(v -> v.getData().length).sum();
        if (sum < sendWindowSize) {
            return true;
        } else {
            return false;
        }


    }

    /**
     * 当收到被ack的消息,删除缓存的发送数据
     */
    private void onAckNr(short ackNr) {
        lastResponseTime = System.currentTimeMillis();
        ackedSeqNr = ackNr;
        //去除缓存中的小于ackNr的缓存数据
        cacheSendUtpPacket.entrySet().removeIf(entry -> (entry.getKey() <= ackNr || entry.getKey() - ackNr >= 32768));
    }


    public void onMessage(UtpMessage msg) {
        try {
            UtpPacket packet = msg.getPacket();
            this.timestampDifferenceMicroseconds = ((int) (System.nanoTime() / 1000 & 0x0000ffffffffL)) - packet.getTimestampMicroseconds();
            this.channel = msg.getChannel();
            //初始化
            switch (packet.getType()) {
                // 终止
                case ST_FIN -> {
                    utpBtFrameMessageDispatcher.closeConnection();
                    isFinished = true;
                }
                //数据帧
                case ST_DATA -> {
                    if (state == State.CONNECTING) {
                        log.error("异常情况");
                        return;
                    }
                    if (state == State.CS_SYN_RECV) {
                        state = State.CS_CONNECTED;
                    }
                    short seqNr = packet.getSeqNr();

                    if (seqNr <= receiveAckNr && !((receiveAckNr - seqNr) >= 32768)) {
                        //忽略，ack指针已经在后面了
                        return;
                    }

                    cacheReceivedUtpPacket.put(seqNr, packet);
                    this.onAckNr(packet.getAckNr());
                    this.checkSendState();


                }
                //收到State ,连接成功，开始发送Data数据
                case ST_STATE -> {
                    this.onAckNr(packet.getAckNr());
                    //状态改为已连接
                    if (state == State.CS_SYN_SENT) {
                        state = State.CS_CONNECTED;
                        this.receiveAckNr = (short) (packet.getSeqNr() - 1);
                    }

                    this.checkSendData();
                }
                //收到syn，返回state
                case ST_SYN -> {
                    //初始化ackNr
                    receiveAckNr = packet.getSeqNr();
                    ackedSeqNr = Integer.MIN_VALUE;
                    cacheSendUtpPacket.clear();
                    cacheReceivedUtpPacket.clear();
                    state = State.CS_SYN_RECV;
                    utpBtFrameMessageDispatcher.setPeer(null);
                    sendStateFrame();


                }
            }
        } catch (Exception e) {
            log.error("error is ", e);
            throw new RuntimeException(e);
        }
    }

    /**
     * 检测并发送state帧
     */
    private synchronized void checkSendState() {
        short handleSeqData = (short) (receiveAckNr + 1);
        UtpPacket utpPacket = cacheReceivedUtpPacket.get(handleSeqData);
        if (utpPacket == null) {
            return;
        }
        this.utpBtFrameMessageDispatcher.dispatcherData(utpPacket.getData());
        cacheReceivedUtpPacket.remove(handleSeqData);

        receiveAckNr = handleSeqData;
        handleSeqData += 1;
        while (true) {
            utpPacket = cacheReceivedUtpPacket.get(handleSeqData);
            if (utpPacket == null) {
                break;
            } else {
                this.utpBtFrameMessageDispatcher.dispatcherData(utpPacket.getData());
                cacheReceivedUtpPacket.remove(handleSeqData);
                receiveAckNr = handleSeqData;
                handleSeqData += 1;
            }
        }
        this.receiveAckNr = (short) (handleSeqData - 1);
        this.sendStateFrame();

    }

    private void sendStateFrame() {
        //发送状态帧
        UtpPacket utpPacket = new UtpPacket();
        utpPacket.setType(UtpPacket.PacketType.ST_STATE);
        utpPacket.setConnectionId(connectionId);
        utpPacket.setWndSize(DEFAULT_WINDOW_SIZE);
        utpPacket.setSeqNr((nextSeqNr));
        utpPacket.setAckNr(receiveAckNr);
        utpPacket.setTimestampDifferenceMicroseconds(this.timestampDifferenceMicroseconds);
        this.write(utpPacket);

    }

    private void addNextPacket(PeerMessage peerMessage) {
        //分包逻辑
        ByteBuf buf = peerMessage.getBuf();

        while (true) {
            if (buf.readableBytes() <= 0) {
                break;
            }
            byte[] data = new byte[Math.min(buf.readableBytes(), 1200)];
            buf.readBytes(data);
            UtpPacket utpPacket = new UtpPacket();
            utpPacket.setType(UtpPacket.PacketType.ST_DATA);
            utpPacket.setData(data);
            utpPacket.setTimestampDifferenceMicroseconds(this.timestampDifferenceMicroseconds);
            utpPacket.setSeqNr(nextSeqNr++);
            if (receiveAckNr != null) {
                utpPacket.setAckNr((short) receiveAckNr);
            }
            utpPacket.setConnectionId(connectionId);
            cacheSendUtpPacket.put(utpPacket.getSeqNr(), utpPacket);
        }


    }


    /**
     * 发送消息 转换成utp packet ,缓存或者发送
     */
    public void write(PeerMessage peerMessage) {
        try {
            Peer peer = peerMessage.getPeer();
            this.utpBtFrameMessageDispatcher.setPeer(peer);
            this.channel = peerMessage.getChannel();

            //判断当前状态
            switch (state) {
                case CONNECTING -> {
                    state = State.CS_SYN_SENT;
                    sentTime = System.currentTimeMillis();
                    UtpPacket utpPacket = new UtpPacket();
                    utpPacket.setType(UtpPacket.PacketType.ST_SYN);
                    utpPacket.setSeqNr(nextSeqNr++);
                    utpPacket.setConnectionId((this.connectionId));
                    utpPacket.setAckNr((short) 0);
                    utpPacket.setWndSize(0);
                    this.synPacket=utpPacket;
                    this.write(utpPacket);
                    this.connectionId++;

                }
                case CS_SYN_SENT -> {
                    //发送了syn 但是还没有回复
                    return;
                }
            }
            this.addNextPacket(peerMessage);
            checkSendData();
        } catch (Exception e) {
            log.error("发送数据包异常：", e);
            throw new RuntimeException(e);
        }

    }


    private void write(UtpPacket utpPacket) {
        ByteBuf byteBuf = utpPacket.encode();
        log.info("发送utp消息{}:{} :{}", ip, port, utpPacket);

        DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress(ip, port));
        channel.writeAndFlush(packet);
    }

    public boolean isConnected() {
        return state == State.CS_CONNECTED;
    }


//

    /// / TODO   // 发送包后添加到重传队列
    /// /    public void addToRetransQueue(UtpPacket packet, Runnable retransTask) {
    /// /        ScheduledFuture<?> future = UtpScheduler.schedule(retransTask, rto, TimeUnit.MILLISECONDS);
    /// /        retransQueue.put(packet.getSeqNr(), new RetransmissionEntry(packet, future));
    /// /    }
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

}
