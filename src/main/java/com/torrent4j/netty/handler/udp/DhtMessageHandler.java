package com.torrent4j.netty.handler.udp;

import com.torrent4j.dht.DhtManager;
import com.torrent4j.dht.model.DhtNode;
import com.torrent4j.kad.NodeId;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.model.PendingPeer;
import com.torrent4j.server.message.DhtReceivedMessage;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.bencode.ArrayBEncodeElement;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import com.torrent4j.utils.bencode.StringBEncodeElement;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
public class DhtMessageHandler extends SimpleChannelInboundHandler<DhtReceivedMessage> {

    private final DhtManager dhtManager;

    private final TaskManager taskManager;

    public DhtMessageHandler(TaskManager taskManager, DhtManager dhtManager) {
        this.taskManager = taskManager;
        this.dhtManager = dhtManager;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DhtReceivedMessage dhtReceivedMessage) throws Exception {
        InetSocketAddress sender = dhtReceivedMessage.getSender();
        BEncodeElement packet = dhtReceivedMessage.getData();

        try {

            // 解码 BEncode消息
            if (packet instanceof DictBEncodeElement message) {
                // 根据消息类型处理
                String type = BEncodeParser.getString(message, "y", StandardCharsets.US_ASCII);


                if ("q".equals(type)) {
                    this.onRequest(message, sender);
                } else if ("r".equals(type)) {
                    //收到响应
                    this.handleResponse(message, sender);
                } else if ("e".equals(type)) {

                    List<BEncodeElement> e = BEncodeParser.getList(message, "e");

                    if (e.get(1) instanceof StringBEncodeElement stringBEncodeElement) {
                        log.error("[DHT]收到错误: {},address:{}:{}", stringBEncodeElement.getString(StandardCharsets.UTF_8), sender.getAddress().getHostAddress(), sender.getPort());
                        byte[] requestData = this.dhtManager.getCache().getIfPresent(ByteUtils.bytes2HexString(BEncodeParser.getBytes(message, "t")));
                        if (requestData != null) {
                            BEncodeElement decode1 = BEncodeParser.decode(requestData);
                            log.error("[DHT]错误的请求为：{}", decode1);
                        }

                    } else {
                        log.error("[DHT]错误码错误: {}", e.get(0));
                    }

                }
            } else {
                log.warn("[DHT]收到未知消息: {}", packet);
            }


        } catch (Exception e) {
            log.error("[DHT]处理包错误: {}", e.getMessage(), e);
        }

    }


    /**
     * 处理响应<br>
     * <a href="https://www.bittorrent.org/beps/bep_0005.html">参考资料</a>
     *
     * @param message 消息
     * @param sender  发送者
     */
    private void handleResponse(DictBEncodeElement message, InetSocketAddress sender) {

        if (message.get("r") instanceof DictBEncodeElement response) {
//            if (response.containsKey("nodes") && response.containsKey("token")) {
//                this.handleFindNode(response, sender);
//            }
            //get_peers
            if (response.containsKey("values")) {
                //收到get_peers
//                log.debug("[DHT]收到get_peers: {}", response.get("values"));
                this.onGetPeersResponse(message, response, sender);




            }

            //find_node
            if (response.containsKey("nodes")) {
                //收到nodes
                this.onFindNodesResponse(response);
            }
            if (response.containsKey("nodes6")) {
                //收到nodes6
//                log.debug("[DHT]收到nodes6: {}", new String(response.get("nodes6").getData(), StandardCharsets.US_ASCII));
                this.onFindNodes6Response(response);
            }
            //没有任何有效数据则是pong
            if (!response.containsKey("values") && !response.containsKey("nodes") && !response.containsKey("nodes6")) {

                this.onPingResponse(response, sender);
            }


        }


    }

    private void onPingResponse(DictBEncodeElement response, InetSocketAddress sender) {
        //ping response
//        log.debug("[DHT]pong node: {}:{} ", sender.getAddress().getHostAddress(), sender.getPort());
        byte[] nodeId = BEncodeParser.getBytes(response, "id");
        DhtNode node = new DhtNode(nodeId, sender.getAddress().getHostAddress(), sender.getPort());
        //添加或更新节点
        if (dhtManager.getRoutingTable().addNode(node)) {
//            log.debug("[DHT]添加节点成功: {}", node);
        }
        if (dhtManager.isRunning()) {
            DhtNode containDhtNode = dhtManager.isContainDhtNode(new NodeId(nodeId));
            //检测路由表大小是否需要find_node
            if (dhtManager.getNodeAmount() < 100) {
                dhtManager.findNode(containDhtNode, dhtManager.getNodeId());
            }
        }

    }


    private void onGetPeersResponse(DictBEncodeElement root, DictBEncodeElement response, InetSocketAddress sender) {
        BEncodeElement values = response.get("values");
        //被查询的id
        byte[] nodeId = BEncodeParser.getBytes(response, "id");
        byte[] token = BEncodeParser.getBytes(response, "token");
//        byte[] infoHashBytes = BencodingParser.getBytes(response, "id");
        byte[] bytes = this.dhtManager.getCache().getIfPresent(ByteUtils.bytes2HexString(BEncodeParser.getBytes(root, "t")));
        if (bytes == null) {
            log.error("[DHT]缓存不存在: {}", bytes);
            return;
        }
        DictBEncodeElement decode = (DictBEncodeElement) BEncodeParser.decode(bytes);
        if (!"get_peers".equals(BEncodeParser.getString(decode, "q", StandardCharsets.US_ASCII))) {
            log.error("[DHT]请求类型错误: {}", decode);
            return;
        }

        DictBEncodeElement a = BEncodeParser.getDict(decode, "a");
        //请求的info_hash
        byte[] infoHashBytes = BEncodeParser.getBytes(a, "info_hash");
        //没有nodes和nodes6 说明该节点足够近，进行宣告
        if (!response.containsKey("nodes") && !response.containsKey("nodes6")) {
            // 宣告
            dhtManager.announcePeer(sender, infoHashBytes, taskManager.getPort(), token);
        }



        if (values instanceof ArrayBEncodeElement valuesList) {
            for (BEncodeElement value : valuesList.getList()) {
                if (value instanceof StringBEncodeElement valueString) {
                    byte[] nodeData = valueString.getStringBytes();
                    PendingPeer pendingPeer = PendingPeer.parseFromDht(nodeData, infoHashBytes);
//                    log.debug("[DHT]寻找到peer: {}", pendingPeer);
                    //保存到dhtManager
                    dhtManager.addPendingPeer(pendingPeer);
                } else {
                    log.error("[DHT]values类型错误: {}", value);
                }


            }
        } else {
            log.error("[DHT]values类型错误: {}", values);
        }


    }

    /**
     * 处理find_nodes6的响应
     */
    private void onFindNodes6Response(DictBEncodeElement response) {
        byte[] nodes6 = BEncodeParser.getBytes(response, "nodes6");

        dhtManager.onFoundNodes6(nodes6);
    }


    /**
     * 处理find_node的响应
     */
    private void onFindNodesResponse(DictBEncodeElement response) {

        byte[] nodes = BEncodeParser.getBytes(response, "nodes");

        dhtManager.onFoundNodes(nodes);
    }


    private void onRequest(DictBEncodeElement message, InetSocketAddress sender) {

        String queryType = BEncodeParser.getString(message, "q", StandardCharsets.US_ASCII);

        String tid = BEncodeParser.getString(message, "t", StandardCharsets.US_ASCII);

        Map<String, Object> response;

        switch (queryType) {
            case "ping":
                if (taskManager.printDhtLog()) {
                    log.debug("[DHT]收到ping: {}", message);
                }
                response = this.onPingRequest(message, sender);
                break;
            case "find_node":
                if (taskManager.printDhtLog()) {
                    log.debug("[DHT]收到find_node: {}", message);
                }
                response = this.onFindNodeRequest(message, sender);
                break;
            case "get_peers":
                if (taskManager.printDhtLog()) {
                    log.debug("[DHT]收到get_peers: {}", message);
                }
                response = this.onGetPeersRequest(message, sender);
                break;
            case "announce_peer":
                if (taskManager.printDhtLog()) {
                    log.debug("[DHT]收到announce_peer: {}", message);
                }
                response = this.onAnnouncePeerRequest(message, sender);
                break;
            default:
                response = this.createErrorResponse(tid, 204, "Method Unknown");
        }

        // 发送响应
        if (response != null) {
            this.sendResponse(sender, response);
        }
    }

    private void sendResponse(InetSocketAddress target, Map<String, Object> response) {
        try {
            byte[] data = BEncodeParser.encode(response);
            ByteBuf byteBuf = Unpooled.wrappedBuffer(data);
            DatagramPacket packet = new DatagramPacket(byteBuf, target);
            taskManager.getUdpServer().getChannel().writeAndFlush(packet);
        } catch (Exception e) {
            log.error("[DHT]发送响应失败: {}", e.getMessage());
        }
    }
    private Map<String, Object> createErrorResponse(String tid, int i, String methodUnknown) {
        //TODO
        return null;
    }

    private Map<String, Object> onAnnouncePeerRequest(DictBEncodeElement message, InetSocketAddress sender) {
        // TODO 校验token
        //TODO 将该node添加至peer表
        return null;
    }

    private Map<String, Object> onGetPeersRequest(DictBEncodeElement message, InetSocketAddress sender) {
        //当前正在查询的 nodeid
        if (message.get("a") instanceof DictBEncodeElement a) {
            byte[] queryingNodeId = BEncodeParser.getBytes(a, "id");
            this.addNode(queryingNodeId, sender);
            byte[] queryId = BEncodeParser.getBytes(a, "info_hash");
            //TODO 生成一个token
            //TODO 先查询peer表没有则查询节点表
            List<DhtNode> closestNodes = this.dhtManager.getRoutingTable().findClosestNodes(new NodeId(queryId), 8);
            Map<String, Object> map = new HashMap<>();
            map.put("id", dhtManager.getNodeId());
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            closestNodes.stream().filter(DhtNode::isIpv4).forEach(node -> buf.writeBytes(node.toNodeData()));
            byte[] byteArray4 = buf.toByteArray();
            if (byteArray4.length > 0) {
                map.put("nodes", byteArray4);
            }
            ByteArrayOutputStream buf6 = new ByteArrayOutputStream();
            closestNodes.stream().filter(DhtNode::isIpv6).forEach(node -> buf6.writeBytes(node.toNodeData()));
            byte[] byteArray = buf6.toByteArray();
            if (byteArray.length > 0) {
                map.put("nodes6", buf6.toByteArray());
            }
            return map;
        } else {
            return null;
        }
    }

    private Map<String, Object> onFindNodeRequest(DictBEncodeElement message, InetSocketAddress sender) {
        //当前正在查询的 nodeid
        DictBEncodeElement a = BEncodeParser.getDict(message, "a");
        byte[] queryingNodeId = BEncodeParser.getBytes(a, "id");
        this.addNode(queryingNodeId, sender);
        byte[] queryId = BEncodeParser.getBytes(a, "target");
        List<DhtNode> closestNodes = this.dhtManager.getRoutingTable().findClosestNodes(new NodeId(queryId), 8);
        Map<String, Object> map = new HashMap<>();
        map.put("id", dhtManager.getNodeId());
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        closestNodes.stream().filter(DhtNode::isIpv4)
                .filter(v -> !Arrays.equals(v.getNodeId().getId(), queryingNodeId))
                .forEach(node -> {
                    buf.writeBytes(node.toNodeData());
                });
        byte[] byteArray4 = buf.toByteArray();
        if (byteArray4.length > 0) {
            map.put("nodes", byteArray4);
        }
        ByteArrayOutputStream buf6 = new ByteArrayOutputStream();
        closestNodes.stream().filter(DhtNode::isIpv6).forEach(node -> {
            buf6.writeBytes(node.toNodeData());
        });
        byte[] byteArray = buf6.toByteArray();
        if (byteArray.length > 0) {
            map.put("nodes6", buf6.toByteArray());
        }
        return map;

    }

    public void addNode(byte[] nodeId, InetSocketAddress address) {
        // 直接添加至node网络

        NodeId nodeIdObj = new NodeId(nodeId);

        DhtNode dhtNode = dhtManager.isContainDhtNode(nodeIdObj);
        if (dhtNode == null) {
            //仅发送ping请求，不加入路由表
            dhtManager.asyncPing(address.getAddress().getHostAddress(), address.getPort());
        } else if (dhtNode.canRequest()) {
            dhtNode.updateRequestTime();
            dhtManager.asyncPing(dhtNode.getIp(), dhtNode.getPort());
        }

    }

    /**
     * 处理PING请求
     */
    private Map<String, Object> onPingRequest(DictBEncodeElement message, InetSocketAddress sender) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", dhtManager.getNodeId());
        return map;
    }
}
