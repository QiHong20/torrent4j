package com.torrent4j.dht;

import com.torrent4j.dht.model.DhtNode;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.utils.Bencoding;
import lombok.extern.slf4j.Slf4j;

import java.net.DatagramPacket;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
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
            Object decode = Bencoding.decode(data);
            if (decode instanceof Map message) {

                // 根据消息类型处理
                String type = new String((byte[]) message.get("y"), StandardCharsets.US_ASCII);
                if ("q".equals(type)) {
                    this.handleQuery(message, sender);
                } else if ("r".equals(type)) {
                    //收到响应
                    this.handleResponse(message, sender);
                } else if ("e".equals(type)) {
                    log.info("收到错误: {}", new String((byte[]) ((ArrayList) message.get("e")).get(1)));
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
    private void handleResponse(Map message, InetSocketAddress sender) {
        log.info("收到响应: {}", message);

        Object r = message.get("r");
        if (r instanceof Map response) {
//            if (response.containsKey("nodes") && response.containsKey("token")) {
//                this.handleFindNode(response, sender);
//            }
            //get_peers
            if (this.havePeers(response)) {
                //收到get_peers
                log.info("收到get_peers: {}", response.get("values"));
                this.handleGetPeersResponse(response);


            }

            //find_node
            if (this.haveNodes(response)) {
                //收到nodes
                log.info("收到nodes: {}", response.get("nodes"));
                this.handleFindNodesResponse(response);
            }
            if (this.haveNodes6(response)) {
                //收到nodes6
                log.info("收到nodes6: {}", response.get("nodes6"));
                this.handleFindNodes6Response(response);
            }
            //没有任何有效数据则是pong
            if (!this.havePeers(response) && !this.haveNodes(response) && !this.haveNodes6(response)) {
                //ping response
                log.info("收到pong: {}", response.get("id"));
                DhtNode node = dhtManager.getNode((byte[]) response.get("id"));
                //添加或更新节点
                dhtManager.addNode(node);
                //检测路由表大小是否需要find_node
                if (dhtManager.getNodeAmount() < 100) {
                    dhtManager.findNode(node, dhtManager.getNodeId());
                }
            }


        }


    }

    private void handleGetPeersResponse(Map response) {
        Object values = response.get("values");
        // 查找的info_hash
        byte[] infoHashBytes = (byte[]) response.get("id");
        if (values instanceof ArrayList valuesList) {
            for (Object value : valuesList) {
                byte[] nodeData = (byte[]) value;

                Peer peer = Peer.parse(nodeData,infoHashBytes);
                log.info("寻找到节点: {}", peer);
                //保存到dhtManager
                dhtManager.addPeer(peer);
            }
        } else {
            log.error("values类型错误: {}", values);
        }


    }

    private void handleFindNodes6Response(Map response) {
        byte[] nodes = (byte[]) response.get("nodes6");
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
    private void handleFindNodesResponse(Map response) {
        byte[] nodes = (byte[]) response.get("nodes");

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

    private boolean havePeers(Map response) {
        return response.containsKey("values");
    }

    /**
     * 判断是否包含nodes6
     */
    private boolean haveNodes6(Map response) {
        return response.containsKey("nodes6");
    }

    /**
     * 判断是否包含nodes
     */
    private boolean haveNodes(Map response) {
        return response.containsKey("nodes");
    }

    private void handleQuery(Map<String, Object> message, InetSocketAddress sender) {
        log.info("收到查询: {}", message);
        String queryType = new String((byte[]) message.get("q"), StandardCharsets.US_ASCII);
        String tid = new String((byte[]) message.get("t"), StandardCharsets.US_ASCII);

        Map<String, Object> response;

        switch (queryType) {
            case "ping":
                response = handlePing(message, sender);
                break;
            case "find_node":
                response = handleFindNode(message, sender);
                break;
            case "get_peers":
                response = handleGetPeers(message, sender);
                break;
            case "announce_peer":
                response = handleAnnouncePeer(message, sender);
                break;
            default:
                response = createError(tid, 204, "Method Unknown");
        }

        // 发送响应
        dhtManager.sendResponse(sender, response);
    }

    private Map<String, Object> createError(String tid, int i, String methodUnknown) {
        return null;
    }

    private Map<String, Object> handleAnnouncePeer(Map<String, Object> message, InetSocketAddress sender) {
        return null;
    }

    private Map<String, Object> handleGetPeers(Map<String, Object> message, InetSocketAddress sender) {
        return null;
    }

    private Map<String, Object> handleFindNode(Map<String, Object> message, InetSocketAddress sender) {


        return null;

    }

    /**
     * 处理PING请求
     */
    private Map<String, Object> handlePing(Map<String, Object> message, InetSocketAddress sender) {
        return null;
    }
}
