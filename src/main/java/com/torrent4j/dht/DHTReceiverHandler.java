package com.torrent4j.dht;

import com.torrent4j.dht.model.DhtNode;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.utils.BencodingParser;
import lombok.extern.slf4j.Slf4j;

import java.net.DatagramPacket;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Slf4j
public class DHTReceiverHandler {

    private final DHTManager dhtManager;

    public DHTReceiverHandler(DHTManager dhtManager) {
        this.dhtManager = dhtManager;
    }

    public void handlePacket(DatagramPacket packet) {
        try {
            byte[] data = Arrays.copyOf(packet.getData(), packet.getLength());
            InetSocketAddress sender = new InetSocketAddress(
                    packet.getAddress(), packet.getPort()
            );
            log.info("收到响应: {}", new String(data, StandardCharsets.US_ASCII));
            // 解码Bencode消息
            BencodingParser.BEncodeElement decode = BencodingParser.decode(data);
            if (decode instanceof BencodingParser.DictBEncodeElement message) {

                // 根据消息类型处理
                String type = BencodingParser.getString(message, "y", StandardCharsets.US_ASCII);

                if ("q".equals(type)) {
                    this.handleQuery(message, sender);
                } else if ("r".equals(type)) {
                    //收到响应
                    this.handleResponse(message, sender);
                } else if ("e".equals(type)) {

                    List<BencodingParser.BEncodeElement> e = BencodingParser.getList(message, "e");

                    if (e.get(1) instanceof BencodingParser.StringBEncodeElement stringBEncodeElement) {
                        log.info("收到错误: {}", stringBEncodeElement.getString(StandardCharsets.UTF_8));
                    } else {
                        log.error("错误码错误: {}", e.get(0));
                    }

                }
            } else {
                log.info("收到未知消息: {}", decode);
            }


        } catch (Exception e) {
            log.error("处理包错误: {}", e.getMessage(), e);
        }
    }

    /**
     * 处理响应<br>
     * 参考资料 https://www.bittorrent.org/beps/bep_0005.html
     *
     * @param message 消息
     * @param sender  发送者
     */
    private void handleResponse(BencodingParser.DictBEncodeElement message, InetSocketAddress sender) {
        log.info("收到响应: {}", message);

        if (message.get("r") instanceof BencodingParser.DictBEncodeElement response) {
//            if (response.containsKey("nodes") && response.containsKey("token")) {
//                this.handleFindNode(response, sender);
//            }
            //get_peers
            if (response.containsKey("values")) {
                //收到get_peers
                log.info("收到get_peers: {}", response.get("values"));
                this.handleGetPeersResponse(response);
            }

            //find_node
            if (response.containsKey("nodes")) {
                //收到nodes
                log.info("收到nodes: {}", response.get("nodes"));
                this.handleFindNodesResponse(response);
            }
            if (response.containsKey("nodes6")) {
                //收到nodes6
                log.info("收到nodes6: {}", response.get("nodes6"));
                this.handleFindNodes6Response(response);
            }
            //没有任何有效数据则是pong
            if (!response.containsKey("values") && !response.containsKey("nodes") && !response.containsKey("nodes6")) {
                //ping response
                log.info("收到pong: {}", response.get("id"));
                DhtNode node = dhtManager.getNode(BencodingParser.getBytes(response, "id"));
                //添加或更新节点
                dhtManager.addNode(node);
                //检测路由表大小是否需要find_node
                if (dhtManager.getNodeAmount() < 100) {
                    dhtManager.findNode(node, dhtManager.getNodeId());
                }
            }


        }


    }

    private void handleGetPeersResponse(BencodingParser.DictBEncodeElement response) {
        BencodingParser.BEncodeElement values = response.get("values");
        // 查找的info_hash
        byte[] infoHashBytes = BencodingParser.getBytes(response, "id");
        if (values instanceof BencodingParser.ArrayBEncodeElement valuesList) {
            for (BencodingParser.BEncodeElement value : valuesList.getList()) {
                if(value instanceof BencodingParser.StringBEncodeElement valueString){
                    byte[] nodeData = valueString.getStringBytes();
                    Peer peer = Peer.parse(nodeData, infoHashBytes);
                    log.info("寻找到节点: {}", peer);
                    //保存到dhtManager
                    dhtManager.addPeer(peer);
                }else{
                    log.error("values类型错误: {}", value);
                }


            }
        } else {
            log.error("values类型错误: {}", values);
        }


    }

    private void handleFindNodes6Response(BencodingParser.DictBEncodeElement response) {
        byte[] nodes = BencodingParser.getBytes(response, "nodes6");

        if (nodes.length % 38 > 0) {
            log.error("nodes6长度错误: {}", nodes.length);
        }
        for (int i = 0; i < nodes.length; i += 38) {
            byte[] nodeData = new byte[38];
            System.arraycopy(nodes, i, nodeData, 0, 38);
            //前20字节为nodeid 后四字为ipv4 最后两个字节为端口号
            DhtNode node = DhtNode.parse(nodeData);
            log.info("收到节点: {}", node);
            //添加到路由表中
            dhtManager.addNode(node);
            dhtManager.asyncPing(node);
        }
    }

    /**
     * 处理find_node的响应
     */
    private void handleFindNodesResponse(BencodingParser.DictBEncodeElement response) {

        byte[] nodes =   BencodingParser.getBytes(response, "nodes");

        if (nodes.length % 26 > 0) {
            log.error("nodes长度错误: {}", nodes.length);
        }

        for (int i = 0; i < nodes.length; i += 26) {
            byte[] nodeData = new byte[26];
            System.arraycopy(nodes, i, nodeData, 0, 26);
            //前20字节为nodeid 后四字为ipv4 最后两个字节为端口号

            DhtNode node = DhtNode.parse(nodeData);
            log.info("收到节点: {}", node);
            //添加到路由表中
            dhtManager.addNode(node);
            dhtManager.asyncPing(node);
        }
    }


    private void handleQuery(BencodingParser.DictBEncodeElement message, InetSocketAddress sender) {
        log.info("收到查询: {}", message);

        String queryType = BencodingParser.getString(message, "q", StandardCharsets.US_ASCII);

        String tid = BencodingParser.getString(message, "t", StandardCharsets.US_ASCII);

        Map<String, Object> response;

        switch (queryType) {
            case "ping":
                response = this.handlePing(message, sender);
                break;
            case "find_node":
                response = this.handleFindNode(message, sender);
                break;
            case "get_peers":
                response = this.handleGetPeers(message, sender);
                break;
            case "announce_peer":
                response = this.handleAnnouncePeer(message, sender);
                break;
            default:
                response = this.createError(tid, 204, "Method Unknown");
        }

        // 发送响应
        dhtManager.sendResponse(sender, response);
    }

    private Map<String, Object> createError(String tid, int i, String methodUnknown) {
        return null;
    }

    private Map<String, Object> handleAnnouncePeer(BencodingParser.DictBEncodeElement message, InetSocketAddress sender) {
        return null;
    }

    private Map<String, Object> handleGetPeers(BencodingParser.DictBEncodeElement message, InetSocketAddress sender) {
        return null;
    }

    private Map<String, Object> handleFindNode(BencodingParser.DictBEncodeElement message, InetSocketAddress sender) {


        return null;

    }

    /**
     * 处理PING请求
     */
    private Map<String, Object> handlePing(BencodingParser.DictBEncodeElement message, InetSocketAddress sender) {
        return null;
    }
}
