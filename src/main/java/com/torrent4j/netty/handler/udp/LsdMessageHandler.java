package com.torrent4j.netty.handler.udp;

import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.enums.PeerSource;
import com.torrent4j.manager.Task;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.PendingPeer;
import com.torrent4j.utils.ByteUtils;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;
import io.netty.util.CharsetUtil;
import lombok.extern.slf4j.Slf4j;

import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;

/**
 * LSD消息处理器：解析收到的广播消息
 */
@Slf4j
public class LsdMessageHandler extends SimpleChannelInboundHandler<DatagramPacket> {
    // 自己的cookie（过滤自己发送的广播）
    private final String selfCookie;
    private final TaskManager taskManager;

    public LsdMessageHandler(TaskManager taskManager, String selfCookie) {
        this.selfCookie = selfCookie;
        this.taskManager = taskManager;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket packet) {
        try {
            // 1. 提取消息内容和发送方信息
            String msg = packet.content().toString(CharsetUtil.UTF_8);
            InetAddress senderIp = packet.sender().getAddress();
            int senderPort = packet.sender().getPort();
            if (!taskManager.getTaskManagerConfig().isEnableLsd()) {
                return;
            }

//                log.debug("\n收到LSD广播，发送方：{}:{}", senderIp, senderPort);
//                log.debug("广播内容：\n{}", msg);

            // 2. 解析LSD消息（按HTTP头格式解析）
            Map<String, String> headers = parseLsdHeaders(msg);

            // 3. 过滤自己发送的广播（通过cookie）
            String cookie = headers.get("cookie");
            if (selfCookie.equals(cookie)) {
                //过滤自己发送的LSD广播
                return;
            }

            // 4. 提取关键信息（BEP-14核心字段）
            String btPortStr = headers.get("Port");
            String[] infoHashes = headers.get("Infohash").split(";"); // 多个infohash用;分隔

            if (btPortStr == null || infoHashes == null) {
                log.debug("LSD消息格式错误，忽略");
                return;
            }

            int btPort = Integer.parseInt(btPortStr);

            // 5. 业务处理：发现了局域网内的Peer，可尝试建立BT连接
            if (taskManager.printLsdLog()) {
                log.debug("发现局域网Peer：");
                log.debug("  IP：{}", senderIp);
                log.debug("  BT端口：{}", btPort);
                log.debug("  种子Infohash：{}", String.join(",", infoHashes));
            }
            // 添加BT连接处理逻辑
            Task task = taskManager.getTask(infoHashes[0]);
            if (task != null && task.isRunning()) {
                task.connectToPeer(new PendingPeer(ConnectionRole.CLIENT, PeerSource.LSD, ByteUtils.hex2Bytes(infoHashes[0]), senderIp.getHostAddress(), btPort));
            }

        } catch (Exception e) {
            log.error("解析LSD消息失败：{}", e.getMessage());
        }
    }

    /**
     * 解析LSD消息的HTTP头（处理多个Infohash的情况）
     */
    private Map<String, String> parseLsdHeaders(String msg) {
        Map<String, String> headers = new HashMap<>();
        String[] lines = msg.split("\r\n");

        // 跳过第一行（BT-SEARCH * HTTP/1.1），遍历所有头行
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                break; // 空行表示头结束
            }

            int colonIndex = line.indexOf(":");
            if (colonIndex == -1) {
                continue;
            }

            String key = line.substring(0, colonIndex).trim();
            String value = line.substring(colonIndex + 1).trim();

            // 处理多个Infohash：用;拼接
            if ("Infohash".equalsIgnoreCase(key)) {
                String existing = headers.get(key);
                if (existing == null) {
                    headers.put(key, value);
                } else {
                    headers.put(key, existing + ";" + value);
                }
            } else {
                headers.put(key, value);
            }
        }
        return headers;
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        System.err.println("LSD监听异常：" + cause.getMessage());
    }
}
