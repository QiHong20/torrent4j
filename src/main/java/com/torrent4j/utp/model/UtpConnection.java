package com.torrent4j.utp.model;

import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.enums.UtpConnectionState;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.PendingPeer;
import com.torrent4j.server.message.UtpMessage;
import com.torrent4j.utils.UtpBaseDelayCalculator;
import com.torrent4j.utils.UtpUtils;
import com.torrent4j.utp.manager.UtpConnectionManager;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.socket.DatagramPacket;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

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

    /**
     * ip
     */

    private final String ip;
    /**
     * 端口
     */
    private final int port;

    @Getter
    private volatile UtpConnectionState state = UtpConnectionState.CONNECTING;

    @Getter
    private final ConnectionRole role;

    /**
     * 下一个序列号
     */
    private short nextSeqNr = 32000;       // 下一个要发送的序列号（初始随机）
    /**
     * 已经接收到的 来自peer序列号
     */
    private Short receiveAckNr = null;
    /**
     * 被peer ack 的序列号
     */
    private short ackedSeqNr = -32768;
    private long lastResponseTime = System.currentTimeMillis();

    /**
     * 缓存的发送数据包（用于重发
     */
    private final Map<Short, UtpPacket> cacheSendUtpPacket = new ConcurrentHashMap<>(); // seqNr → 数据
    /**
     * 缓存的接受数据包（用于拼接
     */
    private final Map<Short, UtpPacket> cacheReceivedUtpPacket = new ConcurrentHashMap<>(); // seqNr → 数据


    // 流量控制
    private static final int DEFAULT_WINDOW_SIZE = 1048576; // 默认接收窗口大小（64KB）
    private int sendWindowSize = DEFAULT_WINDOW_SIZE;
    private int recvWindowSize = DEFAULT_WINDOW_SIZE;

    private Integer timestampDifferenceMicroseconds = null;


    private final UtpBtFrameMessageDispatcher utpBtFrameMessageDispatcher;


    private final TaskManager taskManager;

    /**
     * 本地版本
     */
    private final AtomicLong serialNumber = new AtomicLong(0);
    /**
     * 接收的版本
     */
    private final AtomicLong receiveSerialNumber = new AtomicLong(0);

    /**
     * 50ms 间隔
     */
    private static final long STATE_FRAME_INTERVAL = 50;

//    private final ExecutorService sendExecutor = Executors.newSingleThreadExecutor();


    @Setter
    @Getter
    private PendingPeer pendingPeer;
    private AtomicBoolean finished = new AtomicBoolean(false);


    private final AtomicBoolean stateFramePending = new AtomicBoolean(false);


    private long sentStSynTime = 0;

    private UtpPacket synPacket;

    private UtpBaseDelayCalculator delayCalculator = new UtpBaseDelayCalculator();

    private ScheduledFuture<?> timeoutTask; // 超时任务句柄
    private ScheduledFuture<?> dataReSendTask; // 超时任务句柄

    private final UtpConnectionManager utpConnectionManager;

    private void finished() {
        this.finished.set(true);
        this.release();
        utpConnectionManager.removeUtpConnection(ip, port);
    }



    // 数据重组缓存（如果业务数据被 UTP 分片，需缓存分片数据）
    // 简化版：假设业务数据不分片，直接透传；如需分片重组，可扩展为 Map<Short, ByteBuf> 缓存分片
    public UtpConnection(ConnectionRole role, short connectionId, PendingPeer pendingPeer, TaskManager taskManager, UtpConnectionManager utpConnectionManager) {

        this(role, connectionId, pendingPeer.getIp(), pendingPeer.getPort(), taskManager, utpConnectionManager);
        this.pendingPeer = pendingPeer;
    }

    public UtpConnection(ConnectionRole role, short connectionId, String ip, int port, TaskManager taskManager, UtpConnectionManager utpConnectionManager) {
        this.role = role;
        this.connectionId = connectionId;
        this.utpConnectionManager = utpConnectionManager;
        this.ip = ip;
        this.port = port;
        this.taskManager = taskManager;
        this.utpBtFrameMessageDispatcher = new UtpBtFrameMessageDispatcher(taskManager, ip, port, this);

        this.init();


    }

    private void init() {
        //判断超时任务
        this.startTimeoutTask();
        //检测数据重发任务
        this.startDataReSendTask();
    }

    private void startDataReSendTask() {
        if (dataReSendTask != null) {
            dataReSendTask.cancel(false);
        }
        dataReSendTask = utpConnectionManager.getScheduler().schedule(
                () -> {
                    try {
                        //下面是检测重发
                        this.checkConnection();
                        if (finished.get()) {
                            //客户端才需要重连
                            if (this.role == ConnectionRole.CLIENT) {
                                taskManager.reConnectPeer(this.getPendingPeer());
                            }
                            return;
                        }
                        if (state == UtpConnectionState.CS_CONNECTED) {
                            // 重发消息
                            checkSendData();
                        }
                    } catch (Exception e) {
                        log.error("error is ", e);
                    }
                    this.startDataReSendTask();
                },
                500, // SYN_SENT:5s, CONNECTED:360s
                TimeUnit.MILLISECONDS
        );
    }


    private void startTimeoutTask() {
        if (timeoutTask != null) {
            timeoutTask.cancel(false);
        }
        timeoutTask = utpConnectionManager.getScheduler().schedule(
                () -> {
                    if (finished.get()) return;
                    if (System.currentTimeMillis() - lastResponseTime > (state == UtpConnectionState.CS_SYN_SENT ? 5000 : 360000)) {
                        finished();
                    } else {
                        startTimeoutTask(); // 重新安排下一次检查
                    }
                },
                state == UtpConnectionState.CS_SYN_SENT ? 5000 : 360000, // SYN_SENT:5s, CONNECTED:360s
                TimeUnit.MILLISECONDS
        );
    }




    private void checkConnection() {
        if (state == UtpConnectionState.CS_SYN_SENT) {

            //发送syn数据包
            if (synPacket != null) {
                write(synPacket);
            }
        }

    }

    /**
     * 检测是否发送数据
     */
    public synchronized void checkSendData() {
        //发送了 syn，但是没有返回 syn ack
        if (state == UtpConnectionState.CS_SYN_SENT) {
            return;
        }
        int temp = 0;
        while (true) {
            temp++;
            short curSeqNr = (short) (ackedSeqNr + temp);
            UtpPacket utpPacket = cacheSendUtpPacket.get(curSeqNr);
            if (utpPacket == null) {
                break;
            }
            if (utpPacket.getLastSendTime() > 0L || canSendData(utpPacket.getData().length)) {
                //初始化ack值
//                if (utpPacket.getAckNr() == null) {
//                    if (receiveAckNr == null) {
//                        throw new RuntimeException("异常，nextAckNr还未初始化");
//                    }
//                }
                utpPacket.setAckNr(receiveAckNr);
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

//
//        List<UtpPacket> cacheSendPacketList = cacheSendUtpPacket.values().stream().sorted((a, b) -> Math.toIntExact(a.get_serialNumber() - b.get_serialNumber())).toList();
//
//        for (UtpPacket utpPacket : cacheSendPacketList) {
//            short seqNr = utpPacket.getSeqNr();
//
//            if (seqNr <= ackedSeqNr && !((ackedSeqNr - seqNr) >= 32768)) {
//                continue;
//            }
//            //按照窗口大小发送
////            UtpPacket utpPacket = cacheSendUtpPacket.get(seqNr);
//            //已经发送过的重发的.或者没发过的需要计算剩余窗口
//            if (utpPacket.getLastSendTime() > 0L || canSendData(utpPacket.getData().length)) {
//                //初始化ack值
//                if (utpPacket.getAckNr() == null) {
//                    if (receiveAckNr == null) {
//                        throw new RuntimeException("异常，nextAckNr还未初始化");
//                    }
//                    utpPacket.setAckNr(receiveAckNr);
//                }
//
//                if (utpPacket.canSend()) {
//                    if (utpPacket.getLastSendTime() > 0) {
//                        log.info("重发数据包{}", utpPacket);
//                    }
//                    utpPacket.setLastSendTime(System.currentTimeMillis());
//                    if (utpPacket.getTimestampDifferenceMicroseconds() == null) {
//                        utpPacket.setTimestampDifferenceMicroseconds(this.timestampDifferenceMicroseconds);
//                    }
//                    if (utpPacket.getWndSize() == null) {
//                        //TODO 获取窗口大小
//                        utpPacket.setWndSize(this.sendWindowSize);
//                    }
//                    this.write(utpPacket);
//
//                }
//
//            }
//        }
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
    private synchronized void onAckNr(short ackNr) {
        if (ackedSeqNr > 30000 && ackNr < -30000) {
            //表示一个循环
            long receivedSerialNumber = this.receiveSerialNumber.addAndGet(1);
            ackedSeqNr = ackNr;
            cacheSendUtpPacket.entrySet().removeIf(entry -> {
                if (entry.getValue().getSerialNumber() < receivedSerialNumber) {
                    return true;
                }
                return Objects.equals(entry.getValue().getSerialNumber(), receivedSerialNumber) && entry.getKey() <= ackNr;
            });
        } else {
            long receivedSerialNumber = this.receiveSerialNumber.get();

            if (ackNr <= ackedSeqNr) {
                return;
            }

            ackedSeqNr = ackNr;
            cacheSendUtpPacket.entrySet().removeIf(entry -> {
                if (entry.getValue().getSerialNumber() < receivedSerialNumber) {
                    return true;
                }
                return Objects.equals(entry.getValue().getSerialNumber(), receivedSerialNumber) && entry.getKey() <= ackNr;
            });
        }

    }


    public void onMessage(UtpMessage receiveMsg) {
        lastResponseTime = System.currentTimeMillis();
        try {
            UtpPacket packet = receiveMsg.getPacket();
            this.timestampDifferenceMicroseconds = UtpUtils.getTimestampDifferenceMicroseconds(packet.getTimestampMicroseconds());
            delayCalculator.addDiff(this.timestampDifferenceMicroseconds);
            long ourDelay = delayCalculator.calculateOurDelay(this.timestampDifferenceMicroseconds);
//            log.debug("当前差值：{} 微秒，基准延迟：{} 微秒，缓冲延迟：{} 微秒", this.timestampDifferenceMicroseconds, delayCalculator.getBaseDelayUs(), ourDelay);
//            log.debug("当前ackedSeqNr（被ack的seq ={},nextSeqNr(下一个序列号)={},缓存的中的待发送数据数量={}", ackedSeqNr, nextSeqNr, cacheSendUtpPacket.size());
//            if (utpBtFrameMessageDispatcher.getPeer() != null) {
//                log.debug("待响应的分片数量={}", utpBtFrameMessageDispatcher.getPeer().getRequestingLength());
//            }

            //初始化
            switch (packet.getType()) {
                // 终止
                case ST_FIN -> {
                    utpBtFrameMessageDispatcher.closeConnection();
                    finished();
                    taskManager.getUdpServer().getUtpConnectionManager().removeUtpConnection(this.ip, this.port);
                }
                //数据帧
                case ST_DATA -> {
                    if (state == UtpConnectionState.CONNECTING) {
                        log.error("异常情况");
                        return;
                    }
                    if (state == UtpConnectionState.CS_SYN_RECV) {
                        state = UtpConnectionState.CS_CONNECTED;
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
                    if (state == UtpConnectionState.CS_SYN_SENT) {
                        log.debug("与 {}:{} 成功建立utp连接", this.ip, this.port);
                        state = UtpConnectionState.CS_CONNECTED;
                        this.receiveAckNr = (short) (packet.getSeqNr() - 1);
                    }

                    this.checkSendData();
                }
                //收到syn，返回state
                case ST_SYN -> {
                    //初始化ackNr
                    receiveAckNr = packet.getSeqNr();
                    ackedSeqNr = -32768;
                    cacheSendUtpPacket.clear();
                    cacheReceivedUtpPacket.clear();
                    state = UtpConnectionState.CS_SYN_RECV;
                    utpBtFrameMessageDispatcher.setPeer(null);
                    _sendStateFrame();
                }
            }
        } catch (Exception e) {
            log.error("error is ", e);
            throw new RuntimeException(e);
        }
    }

    /**
     * 检测并发送 state帧
     */
    private void checkSendState() {
        short handleSeqData = (short) (receiveAckNr + 1);
        UtpPacket utpPacket = cacheReceivedUtpPacket.get(handleSeqData);
        if (utpPacket == null) {
            return;
        }
//        log.info("dispatcher packet ,seqNr={}", utpPacket.getSeqNr());
        this.utpBtFrameMessageDispatcher.dispatcherData(utpPacket);
        cacheReceivedUtpPacket.remove(handleSeqData);

        receiveAckNr = handleSeqData;
        handleSeqData += 1;
        while (true) {
            utpPacket = cacheReceivedUtpPacket.get(handleSeqData);
            if (utpPacket == null) {
                break;
            } else {
//                log.debug("dispatcher pakcet ,seqNr={}", utpPacket.getSeqNr());
                this.utpBtFrameMessageDispatcher.dispatcherData(utpPacket);
                cacheReceivedUtpPacket.remove(handleSeqData);
                receiveAckNr = handleSeqData;
                handleSeqData += 1;
            }
        }
        this.receiveAckNr = (short) (handleSeqData - 1);
        this.sendStateFrame();

    }

    private void sendStateFrame() {
        if (stateFramePending.compareAndSet(false, true)) {
            utpConnectionManager.getScheduler().schedule(this::_sendStateFrame, STATE_FRAME_INTERVAL, TimeUnit.MILLISECONDS);
        }
    }

    private void _sendStateFrame() {
        try {
            //发送状态帧
            UtpPacket utpPacket = new UtpPacket(serialNumber.get());
            utpPacket.setType(UtpPacket.PacketType.ST_STATE);
            utpPacket.setConnectionId(connectionId);
            utpPacket.setWndSize(DEFAULT_WINDOW_SIZE);
//        utpPacket.setSeqNr((short) (nextSeqNr-1));
            utpPacket.setSeqNr(nextSeqNr);
            utpPacket.setAckNr(receiveAckNr);
            utpPacket.setTimestampDifferenceMicroseconds(this.timestampDifferenceMicroseconds);
            this.write(utpPacket);
        } finally {
            // 重置状态，允许下一次调度
            stateFramePending.set(false);
        }
    }

    private void addNextPacket(ByteBuf buf) {
        //分包逻辑
        while (true) {
            if (buf.readableBytes() <= 0) {
                break;
            }
            byte[] data = new byte[Math.min(buf.readableBytes(), 1200)];
            buf.readBytes(data);
            short seqNr = nextSeqNr++;
            if (Objects.equals((short) -32768, seqNr)) {
                serialNumber.addAndGet(1);
            }
            UtpPacket utpPacket = new UtpPacket(serialNumber.get());
            utpPacket.setType(UtpPacket.PacketType.ST_DATA);
            utpPacket.setData(data);
            utpPacket.setTimestampDifferenceMicroseconds(this.timestampDifferenceMicroseconds);
            utpPacket.setSeqNr(seqNr);
            if (receiveAckNr != null) {
                utpPacket.setAckNr(receiveAckNr);
            }
            utpPacket.setConnectionId(connectionId);
            cacheSendUtpPacket.put(utpPacket.getSeqNr(), utpPacket);
        }


    }


    /**
     * 发送消息 转换成utp packet ,缓存或者发送
     */
    public void write(ByteBuf byteBuf) {
        try {
            //判断当前状态
            switch (state) {
                case CONNECTING -> {
                    state = UtpConnectionState.CS_SYN_SENT;
                    sentStSynTime = System.currentTimeMillis();
                    short seqNr = nextSeqNr++;
                    if (Objects.equals((short) -32768, seqNr)) {
                        serialNumber.addAndGet(1);
                    }
                    UtpPacket utpPacket = new UtpPacket(serialNumber.get());
                    utpPacket.setType(UtpPacket.PacketType.ST_SYN);
                    utpPacket.setSeqNr(seqNr);

                    utpPacket.setConnectionId((this.connectionId));
                    utpPacket.setAckNr((short) 0);
                    utpPacket.setWndSize(0);
                    this.synPacket = utpPacket;
                    this.write(utpPacket);
                    this.connectionId++;

                }
                case CS_SYN_SENT -> {
                    //发送了syn 但是还没有回复
                    return;
                }
            }
            this.addNextPacket(byteBuf);
            checkSendData();
        } catch (Exception e) {
            log.error("发送数据包异常：", e);
            throw new RuntimeException(e);
        }

    }

    private Channel getChannel() {
        return taskManager.getUdpServer().getChannel();
    }


    private void write(UtpPacket utpPacket) {
        ByteBuf byteBuf = utpPacket.encode();
        if (taskManager.printUtpLog()) {
            log.debug("发送utp消息{}:{} :{}", ip, port, utpPacket);
        }

        DatagramPacket packet = new DatagramPacket(byteBuf, new InetSocketAddress(ip, port));
        getChannel().writeAndFlush(packet);
    }

    public boolean isConnected() {
        return state == UtpConnectionState.CS_CONNECTED;
    }

    /**
     * 主动断开
     */
    public void disconnect() {
        //发送ST_FIN 消息，并且清理数据
        short seqNr = nextSeqNr++;
        if (Objects.equals((short) -32768, seqNr)) {
            serialNumber.addAndGet(1);
        }
        UtpPacket utpPacket = new UtpPacket(serialNumber.get());
        utpPacket.setType(UtpPacket.PacketType.ST_FIN);

        utpPacket.setSeqNr(seqNr);
        utpPacket.setConnectionId((this.connectionId));
        utpPacket.setAckNr(receiveAckNr);
        utpPacket.setWndSize(0);
        this.write(utpPacket);
        finished();

    }

    /**
     * 清理数据
     */
    private void release() {
        this.utpBtFrameMessageDispatcher.release();
//        this.sendExecutor.shutdown();
    }

    public boolean isFinished() {
        return finished.get();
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


}
