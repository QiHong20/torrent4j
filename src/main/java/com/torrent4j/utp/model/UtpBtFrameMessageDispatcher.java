package com.torrent4j.utp.model;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;

/**
 * utp消息，转换成peer能够处理的消息
 * 消息的组合和分割
 *
 */
@Slf4j
public class UtpBtFrameMessageDispatcher {

    private final Peer peer;

    private final ByteBuf cache = Unpooled.buffer();

    public UtpBtFrameMessageDispatcher(Peer peer) {
        this.peer = peer;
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

            //两种情况，bt握手和bt消息，
            if (!peer.isHandshakeReceived()) {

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
                peer.onHandshakeMessage(Unpooled.wrappedBuffer(data));
            } else {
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
