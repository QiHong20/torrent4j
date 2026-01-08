package com.torrent4j.manager.event;

public enum TorrentEventType {
    TORRENT_ADDED,        // 添加下载任务
    TORRENT_STARTED,        // 下载任务启动（开始连接peer/tracker）
    TORRENT_PAUSED,         // 任务暂停（主动暂停/队列限制）
    TORRENT_RESUMED,        // 任务恢复
    TORRENT_COMPLETED,      // 所有文件下载完成（含校验）
    TORRENT_SEEDING,        // 已完成，进入做种状态
    TORRENT_CANCELLED,      // 任务被取消（删除任务）
    TORRENT_QUEUED,         // 任务排队中（等待下载槽位）
    TORRENT_CHECKING,       // 正在校验文件（启动时/断点续传）
    TORRENT_CHECKED,        // 文件校验完成
    TORRENT_ERROR,          // 任务级错误（如元数据解析失败）

    TORRENT_SAVE_RESUME_DATA,//  保存任务保存数据


    FILE_COMPLETED,          //一个文件下载完成

    // ------------------- P2P连接事件 -------------------
    PEER_CONNECT,//PEER 连接握手成功
    PEER_METADATA_HANDSHAKE_SUCCEEDED,// Metadata扩展协议握手成功（如Metadata）
    PEER_DISCONNECTED,      // 与peer断开连接
    PEER_CONNECT_FAILED,    // 连接peer失败
    PEER_CHOKED,            // peer对本地发送choke（停止上传）
    PEER_UNCHOKED,          // peer对本地发送unchoke（允许上传）
    PEER_INTERESTED,        // peer对本地拥有的分片感兴趣
    PEER_UNINTERESTED,      // peer对本地分片不感兴趣
    CHOKED_PEER,            // 本地对PEER发送 choke（停止下载）
    UNCHOKED_PEER,          // 本地对 PEER发送 unchoke（允许下载）
    INTERESTED_PEER,        // 本地对 peer发送 interested（对peer感兴趣）
    UNINTERESTED_PEER,      //  本地对 peer发送 uninterested（对peer不感兴趣）
    PEER_SNUBBED,           // peer长时间无数据传输（标记为snub）
    PEER_UNSNUBBED,         // peer恢复数据传输
    PEER_INCOMING,          // 收到 incoming peer 连接（被动连接）

    // ------------------- 数据传输事件 -------------------
    BLOCK_REQUESTED_BY_PEER,        // peer发送块请求
    BLOCK_REQUESTED,        // 向peer发送块请求
    BLOCK_REQUEST_FAILED,   // 块请求失败（如peer拒绝）
    BLOCK_REQUEST_TIMEOUT,  // 块请求超时（未收到响应）
    BLOCK_FINISHED,         // 成功接收块数据
    BLOCK_UPLOADED,         // 成功上传块数据
    BLOCK_WRITTEN,          // 块数据写入磁盘完成
    BLOCK_DISCARDED,        // 丢弃无效块（如校验失败/重复接收）
    PIECE_DOWNLOADED,       // 分片所有块下载完成
    PIECE_VERIFIED,         // 分片完整校验通过（合并所有块后）
    PIECE_VERIFY_FAILED,    // 分片校验失败（数据损坏）
    PIECE_AVAILABILITY,         // 块数据有效
    PIECE_SEEDED,           // 分片成功上传给其他peer

    // ------------------- 元数据与资源事件-------------------
    METADATA_RECEIVED,      // 成功接收torrent元数据（磁力链接下载）
    METADATA_FAILED,        // 元数据下载失败
    TRACKER_ANNOUNCE,       // 向tracker发送宣告（announce）
    TRACKER_ANNOUNCE_SUCCEEDED, // tracker宣告成功
    TRACKER_ANNOUNCE_FAILED,    // tracker宣告失败
    TRACKER_SCRAPE_SUCCEEDED,   // tracker刮擦成功（获取种子信息）
    TRACKER_SCRAPE_FAILED,      // tracker刮擦失败
    DHT_NODE_ADDED,         // DHT网络添加新节点
    DHT_SEARCH_SUCCEEDED,   // DHT搜索peer成功
    DHT_SEARCH_FAILED,      // DHT搜索peer失败

    // ------------------- 进度与状态更新事件 -------------------
    DOWNLOAD_PROGRESS,      // 下载进度更新（定期触发）
    DOWNLOAD_SPEED,      // 下载进度更新（定期触发）
    UPLOAD_SPEED,      // 下载进度更新（定期触发）
    UPLOAD_PROGRESS,        // 上传进度更新（定期触发）
    DISK_IO_PROGRESS,       // 磁盘IO进度更新（读写速度）
    PEER_COUNT_UPDATED,     // 连接的peer数量更新
    QUEUE_POSITION_UPDATED, // 任务在队列中的位置更新

    // ------------------- 警告事件（非致命错误） -------------------
    WARNING_PEER_INVALID_DATA,  // 收到peer的无效数据
    WARNING_DISK_SPACE_LOW,     // 磁盘空间不足
    WARNING_CONNECTION_LIMIT,   // 达到最大连接数限制
    WARNING_PORT_BLOCKED        // 端口被防火墙阻塞

}
