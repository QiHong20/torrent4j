package com.torrent4j.utp.handler;

import com.torrent4j.manager.TaskManager;
import com.torrent4j.utp.model.UtpPeerMessage;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class UtpPeerMessageHandler extends SimpleChannelInboundHandler<UtpPeerMessage> {
    @Getter
    private final TaskManager taskManager;

    public UtpPeerMessageHandler(TaskManager taskManager) {
        this.taskManager = taskManager;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, UtpPeerMessage msg) throws Exception {

        //TODO 处理utp消息。拼接，完成peer 的握手、metadata握手、等其他数据交互
        log.info("消息");
    }
}
