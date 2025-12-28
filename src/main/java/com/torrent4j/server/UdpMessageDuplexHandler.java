package com.torrent4j.server;

import com.torrent4j.dht.model.PeerDisconnectMessage;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.MseHandshakeMessage;
import com.torrent4j.model.message.send.TorrentMessage;
import com.torrent4j.model.message.send.TorrentPieceMessage;
import com.torrent4j.model.message.send.TorrentRequestMessage;
import com.torrent4j.netty.handler.udp.UtpMessageHandler;
import com.torrent4j.server.message.DhtReceivedMessage;
import com.torrent4j.server.message.PeerMessage;
import com.torrent4j.server.message.PeerOutGoingHandshakeMessage;
import com.torrent4j.server.message.UtpMessage;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utp.model.UtpConnection;
import com.torrent4j.utp.model.UtpPacket;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.channel.socket.DatagramPacket;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class UdpMessageDuplexHandler extends ChannelDuplexHandler {
    private final TaskManager taskManager;

    public UdpMessageDuplexHandler(TaskManager taskManager) {
        this.taskManager = taskManager;
    }

    /**
     * 检测数据包是否为DHT数据包/utp数据包
     * DHT数据包
     *
     * @see com.torrent4j.dht.DhtMessageHandler
     * @see UtpMessageHandler
     */
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof DatagramPacket packet) {
            try {
                // 1. 从 DatagramPacket 中获取数据（Netty 自动管理 ByteBuf，无复用污染）
                ByteBuf buf = packet.content();
//            InetSocketAddress sender = packet.sender();
                // 重要：先检查是否可读，再进行处理
                if (buf.readableBytes() == 0) {
                    return; // 空包直接返回
                }

                byte[] data = new byte[buf.readableBytes()];
                buf.readBytes(data); // 复制数据到字节数组（避免 ByteBuf 释放后失效）
                // 保存读取位置，以便回退
                buf.markReaderIndex();
                //判断是Dht数据包还是utp数据包
                if (data[0] == 'd') {
                    ctx.fireChannelRead(new DhtReceivedMessage(BEncodeParser.decode(data), packet.sender()));
                } else {
                    UtpPacket decode = UtpPacket.decode(data);
                    // 接下来是 UtpMessageHandler处理
                    ctx.fireChannelRead(new UtpMessage(decode, packet.sender()));
                }
            } catch (Exception e) {
                log.error("处理 DHT 数据包失败：" + e);
            }
        } else {
            log.error("异常的udpRead");
            ctx.fireChannelRead(msg);
        }

    }


    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        try {
            //判断消息类型
            //如果是DatagramPacket 则直接发送,DHT消息(Bencode
            if (msg instanceof DatagramPacket) {
                //DHT 消息
                ctx.write(msg, promise);
            } else if (msg instanceof MseHandshakeMessage mseHandshakeMessage) {
                UtpConnection utpConnection = taskManager
                        .getUdpServer()
                        .getUtpConnectionManager().getUtpConnection(mseHandshakeMessage.getIp(), mseHandshakeMessage.getPort());
                //创建一个新的utp连接
                if (utpConnection == null) {
                    utpConnection = taskManager
                            .getUdpServer()
                            .getUtpConnectionManager()
                            .generateClientUtpConnection(mseHandshakeMessage.getIp(), mseHandshakeMessage.getPort(), mseHandshakeMessage.getPendingPeer());
                }
                utpConnection.write(mseHandshakeMessage.getBuf());


            } else if (msg instanceof PeerOutGoingHandshakeMessage peerOutGoingHandshakeMessage) {
                UtpConnection utpConnection = taskManager
                        .getUdpServer()
                        .getUtpConnectionManager().getUtpConnection(peerOutGoingHandshakeMessage.getIp(), peerOutGoingHandshakeMessage.getPort());
                //创建一个新的 UTP连接
                if (utpConnection == null) {
                    utpConnection = taskManager
                            .getUdpServer()
                            .getUtpConnectionManager()
                            .generateClientUtpConnection(peerOutGoingHandshakeMessage.getIp(), peerOutGoingHandshakeMessage.getPort(), peerOutGoingHandshakeMessage.getPendingPeer());
                }
                utpConnection.write(peerOutGoingHandshakeMessage.getBuf());
            }
            //PeerMessage peer消息，转换成utp消息发送
            else if (msg instanceof PeerMessage peerMessage) {
                TorrentMessage torrentMessage = peerMessage.getTorrentMessage();

                if (torrentMessage instanceof PeerDisconnectMessage disconnectMessage) {
                    //断开连接
                    UtpConnection utpConnection = taskManager
                            .getUdpServer()
                            .getUtpConnectionManager().getUtpConnection(peerMessage.getPeer().getIp(), peerMessage.getPeer().getPort());
                    if (utpConnection != null) {
                        utpConnection.disconnect();
                        taskManager
                                .getUdpServer()
                                .getUtpConnectionManager().removeUtpConnection(peerMessage.getPeer().getIp(), peerMessage.getPeer().getPort());
                    }
                } else {
                    UtpConnection utpConnection = taskManager
                            .getUdpServer()
                            .getUtpConnectionManager().getUtpConnection(peerMessage.getPeer().getIp(), peerMessage.getPeer().getPort());
                    //创建一个新的 utp 连接
                    if (utpConnection == null) {
//                        utpConnection = taskManager
//                                .getUdpServer()
//                                .getUtpConnectionManager()
//                                .generateClientUtpConnection(peerMessage.getPeer().getIp(), peerMessage.getPeer().getPort(), null);
                        //已经断开连接
                        return;
                    }

                    ByteBuf message = torrentMessage.toMessage();
                    if (torrentMessage instanceof TorrentPieceMessage torrentPieceMessage) {
                        log.debug("发送{}，{}消息:{}", torrentMessage.getPeer().getIpPort(), torrentMessage.getType().getChineseDesc(), torrentPieceMessage.getPieceIndex());
                    } else if (torrentMessage instanceof TorrentRequestMessage torrentRequestMessage) {
                        log.debug("发送{}，{}消息:{}:{},message:{}", torrentMessage.getPeer().getIpPort(), torrentMessage.getType().getChineseDesc(), torrentRequestMessage.getPieceIndex(), torrentRequestMessage.getBlockIndex(), ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(message)));

                    } else {
                        log.debug("发送{}，{}消息:{}", torrentMessage.getPeer().getIpPort(), torrentMessage.getType().getChineseDesc(), ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(message)));
                    }
                    utpConnection.write(message);
                }


            } else {
                log.error("异常的情况data is :{}", msg.getClass().getSimpleName());
                ctx.write(msg, promise);
            }

        } catch (Exception e) {
            log.error("error is ", e);
            throw e;
        }
    }

}

