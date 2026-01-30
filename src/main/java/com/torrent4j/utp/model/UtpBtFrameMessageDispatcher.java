package com.torrent4j.utp.model;

import com.torrent4j.exception.MseVCVerifyException;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.Peer;
import com.torrent4j.model.message.receive.TorrentReceiveKeepAliveMessage;
import com.torrent4j.model.message.receive.TorrentReceiveMessage;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * utp消息，转换成peer能够处理的消息
 * 消息的组合和分割
 *
 */
@Slf4j
public class UtpBtFrameMessageDispatcher {

    @Setter
    @Getter
    private Peer peer;
    private final TaskManager taskManager;

    private final String ip;
    private final int port;

    private final ByteBuf cache = Unpooled.buffer();

    //缓存下消息长度。Rc4解密是按照顺序的。只能读一次
    private Integer length;

    @Getter
    private final UtpConnection utpConnection;

    private final ExecutorService messageReceive = Executors.newSingleThreadExecutor();


    private volatile boolean isRelease = false;

    public UtpBtFrameMessageDispatcher(TaskManager taskManager, String ip, int port, UtpConnection utpConnection) {
        this.taskManager = taskManager;
        this.ip = ip;
        this.port = port;

        this.utpConnection = utpConnection;
    }


    /**
     * 接收到数据后处理，内部主要完成了 消息的切分和组合
     *
     */
    public void dispatcherData(UtpPacket utpPacket) {

        byte[] data = utpPacket.getData();
        if (messageReceive.isShutdown()) {
            return;
        }
        messageReceive.submit(() -> {
            synchronized (cache) {
                try {
                    if (isRelease) {
                        return;
                    }
                    cache.writeBytes(data);
//        log.info("转发给peer处理的真实数据,{}", ByteUtils.bytes2HexString(data));
                    this._dispatcherData();
                } catch (MseVCVerifyException e) {
//                log.error("MseVCVerifyException, peer:{}", peer != null ? peer.getIpPort() : "", e);
                    release();
                } catch (Exception e) {
                    log.error("dispatcher error, peer:{}", peer != null ? peer.getIpPort() : "", e);
                    release();
                }
            }

        });
    }

    private void _dispatcherData() {
        if (utpConnection.isFinished()) {
            return;
        }
        if (isRelease) {
            return;
        }

        if (cache.readableBytes() <= 0) {
            return;
        }
        if (peer == null) {
            if (cache.readableBytes() < 68) {
                return;
            }
            this.peer = taskManager.onFrontMessage(taskManager.getUdpServer().getChannel(), ip, port, cache);
        } else {

            while (cache.readableBytes() >= 4) {
                if (length == null) {
                    // 读取消息长度
                    byte[] lengthBytes = new byte[4];
                    cache.readBytes(lengthBytes);
                    lengthBytes = peer.decrypt(lengthBytes);
                    length = ByteUtils.bytes2Int(lengthBytes);
                }

                if (length == 0) {
                    // Keep-alive消息，忽略
                    length = null;
                    peer.onMessage(new TorrentReceiveKeepAliveMessage(peer));
                    continue;
                }
                if (length > 655360) {
                    log.error("异常情况 peer:{},length>655360", peer != null ? peer.getIpPort() : "");
                    throw new RuntimeException("异常情况");
                }
                if (length < 0) {
                    log.error("异常情况 peer:{},length<0", peer != null ? peer.getIpPort() : "");

                    throw new RuntimeException("异常情况");
                }

                if (cache.readableBytes() < length) {
                    // 数据不完整，重置并等待更多数据
                    return;
                }
                utpConnection.sendStateFrameNow();
                byte[] payload = new byte[length];
                cache.readBytes(payload);

                TorrentReceiveMessage receiveMessage = TorrentReceiveMessage.decodeMessage(peer, payload);
                if (taskManager.printUtpLog()) {
                    log.debug("[utp]dispatcherData:{} 收到消息:{},length:{}", peer != null ? peer.getIpPort() : "", receiveMessage.getChineseDesc(), length);
                }
                peer.onMessage(receiveMessage);
                length = null;
            }
        }
    }

    public void closeConnection() {
        if (peer != null) {
            peer.closeConnection();
        }
    }

    public void release() {
        synchronized (cache) {
            if (isRelease) {
                return;
            }
            this.isRelease = true;

            this.cache.release();

            this.messageReceive.shutdown();
        }
    }

    /**
     * 获取缓存的字节数量
     *
     * @return 缓存的字节数量
     */
    public long getCacheBytes() {
        return cache.readableBytes();
    }
}
