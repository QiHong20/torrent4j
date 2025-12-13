//package com.torrent4j.utp.manager;
//
//import com.torrent4j.utp.model.UtpConnection;
//
//import java.net.InetSocketAddress;
//
///**
// * utp 连接管理器
// */
//public class UtpConnectionManager {
//    /**
//     * 创建新的 UTP 客户端连接（主动发起连接）
//     * @param remoteAddr 远程服务器地址
//     * @return 新创建的 UTP 连接
//     */
//    public UtpConnection createClientConnection(InetSocketAddress remoteAddr) {
//        // 生成唯一的 client connectionId（16位随机数）
//        short connectionId = (short) RANDOM.nextInt(Short.MAX_VALUE);
//        // 构建连接唯一标识
//        String connKey = buildConnKey(connectionId, remoteAddr);
//        // 检查连接是否已存在
//        if (activeConnections.containsKey(connKey)) {
//            throw new IllegalStateException("UTP connection to " + remoteAddr + " with connId " + connectionId + " already exists");
//        }
//        // 创建连接实例
//        UtpConnection conn = new UtpConnection(
//                connectionId,
//                UtpConnectionRole.CLIENT,
//                remoteAddr,
//                eventLoop,
//                this::removeConnection // 连接关闭时的回调（从管理器中移除）
//        );
//        // 标记连接状态为"未建立"
//        conn.setState(UtpConnectionState.CONNECTING);
//        // 添加到活跃连接
//        activeConnections.put(connKey, conn);
//        // 回调监听器：连接创建
//        if (connectionListener != null) {
//            connectionListener.onConnectionCreated(conn);
//        }
//        return conn;
//    }
//
//
//}
