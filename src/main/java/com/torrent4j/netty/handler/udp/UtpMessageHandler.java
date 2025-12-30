package com.torrent4j.netty.handler.udp;

import com.torrent4j.manager.TaskManager;
import com.torrent4j.server.message.UtpMessage;
import com.torrent4j.utils.NetUtils;
import com.torrent4j.utp.model.UtpPacket;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;

@Slf4j
public class UtpMessageHandler extends SimpleChannelInboundHandler<UtpMessage> {
    @Getter
    private final TaskManager taskManager;

    public UtpMessageHandler(TaskManager taskManager) {
        this.taskManager = taskManager;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, UtpMessage msg) throws Exception {

        // 处理utp消息。拼接，完成peer 的握手、metadata握手、等其他数据交互
        UtpPacket packet = msg.getPacket();
        String hostAddress = msg.getSender().getAddress().getHostAddress();
        int port = msg.getSender().getPort();
        if (taskManager.printUtpLog()) {
            log.info("收到utp消息 {}:{} ：{}", hostAddress, port, packet);
        }

        taskManager
                .getUdpServer()
                .getUtpConnectionManager()
                .onMessage(msg);



    }

    public static void main(String[] args) {
        String ipv6 = "240e:03b4:3811:7b11:0000:0000:0000:0e75";
        String ipv62 = "240e:3b4:3811:7b11:0:0:0:e75";
        byte[] bytes1 = NetUtils.parseIpToBytes(ipv6);


        byte[] bytes = NetUtils.parseIpToBytes(ipv62);

        System.out.println(Arrays.equals(bytes, bytes1));


        System.out.println(NetUtils.convertIp(bytes));
        System.out.println(NetUtils.convertIp(bytes1));
    }
}
