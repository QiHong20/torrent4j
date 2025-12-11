# torrent4j

基于 **Java + Netty** 开发的高性能 BitTorrent 客户端实现，支持 DHT 网络、Peer 连接管理、元数据交换、分片下载/上传、快速扩展协议等 BT 核心协议，具备高并发、低资源占用的特点。

## 项目特性

### 🔧 核心协议支持
1. **DHT 网络完整实现**
    - 遵循 BEP-5 规范，支持 `ping`/`find_node`/`get_peers`/`announce_peer` 等核心 DHT 消息处理
    - 内置路由表管理、节点存活检测、异步节点发现机制，支持 IPv4/IPv6 双栈
    - 基于 Netty UDP 通道实现高效 DHT 消息收发，搭配内部缓存机制优化请求响应匹配

2. **标准 BT Peer 协议**
    - 支持 Peer 握手、Bitfield 交换、`request`/`piece`/`cancel` 等基础消息交互
    - 实现 Choke/Unchoke 流量控制机制，优化分片请求优先级
    - 内置 Peer 心跳保活机制，自动清理超时无效连接

3. **扩展协议支持**
    - 元数据交换（BEP-9）：支持磁力链接解析，分片下载并校验 torrent 元数据
    - 快速扩展协议（BEP-6）：支持 `HaveAll`/`HaveNone` 消息，减少冗余交互
    - UT-PEX 扩展：实现 Peer 交换，提升节点发现效率

### 🚀 高性能架构设计
1. **Netty 驱动的网络 IO**
    - 基于 Netty NIO 框架实现 UDP/TCP 通信，避免 BIO 阻塞问题
    - 优化 EventLoop 线程模型，分离 IO 线程与业务线程，提升并发处理能力
    - 支持 Channel 生命周期监听，自动清理断开连接的资源

2. **异步任务与缓存优化**
    - 分片下载/上传任务异步化处理，基于线程池调度避免主线程阻塞
    - 采用 Guava Cache 实现分片数据缓存，支持 LRU 淘汰策略，减少文件 IO 次数
    - Netty 内置 `AttributeKey` 实现 Channel 级缓存，管理 Peer 会话状态，自动随 Channel 销毁释放

3. **内存与资源管理**
    - 基于 Netty `ByteBuf` 实现零拷贝数据传输，减少内存拷贝开销
    - 分片校验采用 SHA-1 算法，确保数据完整性；校验完成后自动释放内存缓存
    - 统一日志管理（基于 Logback），支持控制台与文件双输出，可配置日志级别

### 📦 模块化设计
| 模块                | 功能描述                                                                 |
|---------------------|--------------------------------------------------------------------------|
| `dht`               | DHT 网络管理、节点发现、消息编解码、路由表维护                           |
| `peer`              | Peer 连接管理、握手协议、消息处理、流量控制                               |
| `piece`             | 分片下载/上传、数据校验、缓存管理、文件写入                               |
| `metadata`          | 元数据分片解析、磁力链接处理、torrent 文件加载与解析                     |
| `utils`             | Bencode 编解码、字节数组工具、哈希计算、日志工具等通用功能               |

## 协议参考
- [BEP-3: BitTorrent 协议规范](https://www.bittorrent.org/beps/bep_0003.html)
- [BEP-5: DHT 协议](https://www.bittorrent.org/beps/bep_0005.html)
- [BEP-6: 快速扩展协议](https://www.bittorrent.org/beps/bep_0006.html)
- [BEP-9: 元数据交换扩展](https://www.bittorrent.org/beps/bep_0009.html)

## 快速开始

### 环境要求
- JDK 17 及以上
- Maven 3.6+

### 编译与运行
1. **克隆项目**
```bash
git clone https://gitee.com/qq245521957/torrent4j.git
cd torrent4j
```

