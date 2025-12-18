package com.torrent4j.utp.model;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.TaskManager;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

/**
 * utp消息，转换成peer能够处理的消息
 * 消息的组合和分割
 *
 */
@Slf4j
public class UtpBtFrameMessageDispatcher {

    @Setter
    private Peer peer;
    private final TaskManager taskManager;

    private final String ip;
    private final int port;

    private final ByteBuf cache = Unpooled.buffer();

    private final UtpConnection utpConnection;

    public UtpBtFrameMessageDispatcher(TaskManager taskManager, String ip, int port, UtpConnection utpConnection) {
        this.taskManager = taskManager;
        this.ip = ip;
        this.port = port;

        this.utpConnection = utpConnection;
    }

    public UtpBtFrameMessageDispatcher(Peer peer, UtpConnection utpConnection) {
        this.taskManager = peer.getTask().getTaskManager();
        this.peer = peer;
        this.ip = peer.getIp();
        this.port = peer.getPort();
        this.utpConnection = utpConnection;
    }

    /**
     * 接收到数据后处理，内部主要完成了 消息的切分和组合
     *
     */
    public synchronized void dispatcherData(byte[] data) {
        cache.writeBytes(data);
//        log.info("转发给peer处理的真实数据,{}", ByteUtils.bytes2HexString(data));

        this._dispatcherData();


    }

    private synchronized void _dispatcherData() {

        while (true) {
            if (cache.readableBytes() <= 0) {
                return;
            }
            cache.markReaderIndex();
            if (peer == null) {
                if (cache.readableBytes() < 68) {
                    return;
                }
                byte b = cache.readByte();
                if (b != 0x13) {
                    peer.closeConnection();
                    log.error("收到非法数据，关闭连接");
                    return;
                }
                cache.resetReaderIndex();
                if (cache.readableBytes() < 68) {
                    return;
                }
                byte[] data = new byte[68];
                cache.readBytes(data);
                this.peer = taskManager.onHandshakeMessage(taskManager.getUdpServer().getChannel(), ip, port, Unpooled.wrappedBuffer(data));
            }
           /* //两种情况，bt握手和bt消息，
            else if (!peer.isHandshakeReceived()) {

                if (cache.readableBytes() < 68) {
                    return;
                }
                byte b = cache.readByte();
                if (b != 0x13) {
                    peer.closeConnection();
                    log.error("收到非法数据，关闭连接");
                    return;
                }
                cache.resetReaderIndex();
                if (cache.readableBytes() < 68) {
                    return;
                }
                byte[] data = new byte[68];
                cache.readBytes(data);
                peer.onHandshakeDone(Unpooled.wrappedBuffer(data));
            }*/ else {
                int length = cache.readInt();
                if (cache.readableBytes() < length) {
                    cache.resetReaderIndex();
                    return;
                }
                if (length <= 0) {
                    peer.onHeartBeat();
                } else {
                    byte msgType = cache.readByte();
                    byte[] data = new byte[length - 1];
                    cache.readBytes(data);

                    peer.onMessage(msgType, data);
                }

            }
        }
    }

    public void closeConnection() {
        if (peer != null) {
            peer.closeConnection();

        }
    }
}
