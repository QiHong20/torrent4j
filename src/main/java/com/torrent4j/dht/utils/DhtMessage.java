package com.torrent4j.dht.utils;

import java.util.List;
import java.util.Map;

public class DhtMessage {
    public static Map<String, Object> getGetPeersQueryData(String transactionId, String nodeId, String infoHash) {
        return Map.of(
                "t", transactionId,
                "y", "q",
                "q", "get_peers",
                "a", Map.of(
                        "id", nodeId,          // 40字符16进制
                        "info_hash", infoHash  // 40字符16进制
                )
        );

    }

    /**
     * 构建find_node查询消息
     */
    public static Map<String, Object> buildFindNodeQuery(String transactionId,
                                                         byte[] nodeIdBytes,
                                                         byte[] targetIdBytes) {
        return Map.of(
                "t", transactionId,
                "y", "q",
                "q", "find_node",
                "a", Map.of(
                        "id", nodeIdBytes,      // 查询者节点ID
                        "target", targetIdBytes // 目标节点ID
                )
        );

    }
    /**
     * 构建get_peers查询消息
     */
    public static Map<String, Object> buildGetPeersQuery(String transactionId,byte[] nodeIdBytes,byte[] targetNodeIdBytes){
        return Map.of(
                "t", transactionId,
                "y", "q",
                "q", "get_peers",
                "a", Map.of(
                        "id", nodeIdBytes,      // 获取者节点ID
                        "info_hash", targetNodeIdBytes // 获取的资源ID
                )
        );
    }

    /**
     * 构建ping查询消息
     */
    public static Map<String, Object> buildPingQuery(String transactionId,
                                                     byte[] nodeId) {
        return Map.of(
                "t", transactionId,
                "y", "q",
                "q", "ping",
                "a", Map.of(
                        "id", nodeId  // 查询者节点ID
                )
        );
    }

    /**
     * 构建announce_peer查询消息
     */
    public static Map<String, Object> buildAnnouncePeerQuery(String transactionId,
                                                             byte[] nodeId,
                                                             byte[] infoHash,
                                                             int port,
                                                             String token) {
        return Map.of(
                "t", transactionId,
                "y", "q",
                "q", "announce_peer",
                "a", Map.of(
                        "id", nodeId,       // 宣布者节点ID
                        "info_hash", infoHash, // 资源infohash
                        "port", port,       // 监听端口
                        "token", token      // 之前获得的token
                )
        );
    }
    // ==================== 2. 响应消息构建 ====================

    /**
     * 构建通用成功响应
     */
    public static Map<String, Object> buildSuccessResponse(String transactionId,
                                                           byte[] nodeId) {
        return Map.of(
                "t", transactionId,
                "y", "r",
                "r", Map.of(
                        "id", nodeId
                )
        );
    }

    /**
     * 构建get_peers响应（有peers）
     */
    public static Map<String, Object> buildGetPeersResponseWithPeers(
            String transactionId,
            byte[] nodeId,
            String token,
            List<String> peers) {  // peers格式: "ip:port" 或 compact格式

        return Map.of(
                "t", transactionId,
                "y", "r",
                "r", Map.of(
                        "id", nodeId,
                        "token", token,
                        "values", peers
                )
        );
    }

    /**
     * 构建get_peers响应（无peers，返回节点）
     */
    public static Map<String, Object> buildGetPeersResponseWithNodes(
            String transactionId,
            byte[] nodeId,
            String token,
            String nodesCompact) {  // nodes的compact编码

        return Map.of(
                "t", transactionId,
                "y", "r",
                "r", Map.of(
                        "id", nodeId,
                        "token", token,
                        "nodes", nodesCompact
                )
        );
    }

    /**
     * 构建find_node响应
     */
    public static Map<String, Object> buildFindNodeResponse(
            String transactionId,
            byte[] nodeId,
            String nodesCompact) {  // nodes的compact编码

        return Map.of(
                "t", transactionId,
                "y", "r",
                "r", Map.of(
                        "id", nodeId,
                        "nodes", nodesCompact
                )
        );
    }

    /**
     * 构建ping响应（pong）
     */
    public static Map<String, Object> buildPingResponse(String transactionId,
                                                        byte[] nodeId) {
        return buildSuccessResponse(transactionId, nodeId);
    }

    /**
     * 构建announce_peer响应
     */
    public static Map<String, Object> buildAnnouncePeerResponse(String transactionId,
                                                                byte[] nodeId) {
        return buildSuccessResponse(transactionId, nodeId);
    }

    // ==================== 3. 错误消息构建 ====================

    /**
     * 构建错误响应
     */
    public static Map<String, Object> buildErrorResponse(String transactionId,
                                                         int code,
                                                         String message) {
        return Map.of(
                "t", transactionId,
                "y", "e",
                "e", List.of(code, message)
        );
    }

}
