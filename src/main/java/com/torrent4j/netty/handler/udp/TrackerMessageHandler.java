package com.torrent4j.netty.handler.udp;

import com.torrent4j.manager.TaskManager;
import com.torrent4j.server.message.TrackerMessage;
import com.torrent4j.utils.ByteUtils;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TrackerMessageHandler extends SimpleChannelInboundHandler<TrackerMessage> {
    @Getter
    private final TaskManager taskManager;

    public TrackerMessageHandler(TaskManager taskManager) {
        this.taskManager = taskManager;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, TrackerMessage msg) throws Exception {

        // 处理utp消息。拼接，完成peer 的握手、metadata握手、等其他数据交互
        byte[] data = msg.getData();
        String hostAddress = msg.getSender().getAddress().getHostAddress();
        int port = msg.getSender().getPort();
        if (taskManager.printTrackerLog()) {
            log.info("收到tracker消息 {}:{} ：{}", hostAddress, port, ByteUtils.bytes2HexString(data));
        }

        //TODO 处理tracker消息
//        taskManager
//                .getUdpServer()
//                .getUtpConnectionManager()
//                .onMessage(msg);


    }


}
