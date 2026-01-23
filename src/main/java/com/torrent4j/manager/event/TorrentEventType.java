package com.torrent4j.manager.event;

public enum TorrentEventType {
    TORRENT_ADDED,        // 添加下载任务
    TORRENT_STARTED,        // 下载任务启动（开始连接peer/tracker）
    TORRENT_PAUSED,         // 任务暂停（主动暂停/队列限制）
    TORRENT_STOPPED,         // 任务停止（主动停止/队列限制）
    TORRENT_RESUMED,        // 任务恢复
    TORRENT_COMPLETED,      // 所有文件下载完成（含校验）
    TORRENT_CANCELLED,      // 任务被取消（删除任务）
    TORRENT_CHECKING,       // 正在校验文件（启动时/断点续传）
    TORRENT_CHECKED,        // 文件校验完成
    TORRENT_ERROR,          // 任务级错误（如元数据解析失败）

    TORRENT_SAVE_RESUME_DATA,//  保存任务保存数据


    FILE_COMPLETED,          //一个文件下载完成

    // ------------------- P2P连接事件 -------------------
    PEER_CONNECT,//PEER 连接握手成功
    PEER_METADATA_HANDSHAKE_SUCCEEDED,// Metadata扩展协议握手成功（如Metadata）
    PEER_DISCONNECTED,      // 与 peer 断开连接
    PEER_STATUS,      // 与peer状态变化 （choke interest/download/upload
    PEER_CONNECT_FAILED,    // 连接 peer失败
    PEER_SNUBBED,           // peer长时间无数据传输（标记为snub）
    PEER_UNSNUBBED,         // peer 恢复数据传输
    PEER_INCOMING,          // 收到 incoming peer 连接（被动连接）

    // ------------------- 数据传输事件 -------------------
    BLOCK_REQUESTED_BY_PEER,        // peer 发送块请求
    BLOCK_REQUESTED,        // 向 peer发送块请求
    BLOCK_REQUEST_FAILED,   // 块请求失败（如peer拒绝）
    BLOCK_REQUEST_TIMEOUT,  // 块请求超时（未收到响应）
    BLOCK_FINISHED,         // 成功接收块数据
    BLOCK_UPLOADED,         // 成功上传块数据
    BLOCK_WRITTEN,          // 块数据写入磁盘完成
    BLOCK_DISCARDED,        // 丢弃无效块（如校验失败/重复接收）
    PIECE_DOWNLOADING,       // 分片下载中事件（分片包含的所有块均下载完成）
    PIECE_DOWNLOADED,       // 分片所有块下载完成
    PIECE_VERIFIED,         // 分片完整校验通过（合并所有块后）
    PIECE_VERIFY_FAILED,    // 分片校验失败（数据损坏）
    PIECE_SEEDED,           // 分片成功上传给其他 peer

    // ------------------- 元数据与资源事件-------------------
    METADATA_RECEIVED,      // 成功接收torrent元数据（磁力链接下载）
    METADATA_FAILED,        // 元数据下载失败
    TRACKER_ANNOUNCE,       // 向tracker发送宣告（announce）
    TRACKER_ANNOUNCE_SUCCEEDED, // tracker 宣告成功
    TRACKER_ANNOUNCE_FAILED,    // tracker 宣告失败
    TRACKER_SCRAPE_SUCCEEDED,   // tracker 刮擦成功（获取种子信息）
    TRACKER_SCRAPE_FAILED,      // tracker 刮擦失败
    DHT_NODE_ADDED,         // DHT 网络添加新节点
    DHT_GET_PEERS,   // DHT 搜索peer成功
    DHT_FIND_NODE,   // DHT 搜索NODE成功
    DHT_NODE_INVALID,         // DHT 节点失效
    DHT_ANNOUNCE, // DHT 宣告成功

    // ------------------- 进度与状态更新事件 -------------------
    DOWNLOAD_PROGRESS,      // 下载进度更新（定期触发）
    DOWNLOAD_SPEED,      // 下载进度更新（定期触发）
    UPLOAD_SPEED,      // 下载进度更新（定期触发）
    UPLOAD_PROGRESS,        // 上传进度更新（定期触发）
    DISK_IO_PROGRESS,       // 磁盘IO进度更新（读写速度）
    PEER_COUNT_UPDATED,     // 连接的 peer数量更新
    QUEUE_POSITION_UPDATED, // 任务在队列中的位置更新

    // ------------------- 警告事件（非致命错误） -------------------
    WARNING_PEER_INVALID_DATA,  // 收到 peer的无效数据
    WARNING_DISK_SPACE_LOW,     // 磁盘空间不足
    WARNING_CONNECTION_LIMIT,   // 达到最大连接数限制
    WARNING_PORT_BLOCKED        // 端口被防火墙阻塞

}
