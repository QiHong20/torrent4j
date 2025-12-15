package com.torrent4j.utp.handler;

import com.torrent4j.manager.TaskManager;
import com.torrent4j.server.message.UtpMessage;
import com.torrent4j.utp.model.UtpConnection;
import com.torrent4j.utp.model.UtpPacket;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Objects;

@Slf4j
public class UtpMessageHandler extends SimpleChannelInboundHandler<UtpMessage> {
    @Getter
    private final TaskManager taskManager;

    public UtpMessageHandler(TaskManager taskManager) {
        this.taskManager = taskManager;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, UtpMessage msg) throws Exception {

        //TODO 处理utp消息。拼接，完成peer 的握手、metadata握手、等其他数据交互
        UtpPacket packet = msg.getPacket();
        log.info("收到utp消息 ：{}", packet);

        short connectionId = packet.getConnectionId();

        UtpConnection utpConnection = taskManager.getUdpServer().getUtpConnectionManager().getUtpConnection(msg.getSender());
        if (utpConnection == null || Objects.equals(utpConnection.getConnectionId(), connectionId)) {
            //TODO 初始化一个utpConnection对象
            log.info("初始化一个utpConnection对象");
        } else {
            utpConnection.onMessage(msg);
        }
    }
}
