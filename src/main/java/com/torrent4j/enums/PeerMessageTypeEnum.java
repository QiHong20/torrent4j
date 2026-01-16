package com.torrent4j.enums;


import java.util.Objects;

/**
 * BitTorrent 协议 Peer 消息类型枚举
 * 0 - choke 0 - 阻塞
 * 1 - unchoke 1-不累
 * 2 - interested 2 - 感兴趣
 * 3 - not interested 3 - 不感兴趣
 * 4 - have 有
 * 5 - bitfield 5 - 位域
 * 6 - request 请求
 * 7 - piece 块
 * 8 - cancel 8 - 取消
 * 9 - port
 * 13 - suggest
 * 14 - have all
 * 15 - have none
 * 16 - reject
 * 17 - allowed fast
 * 20 - metadata extension
 * 参考标准：https://wiki.theory.org/BitTorrentSpecification#Messages
 * 补充扩展：BEP-0009（metadata 扩展消息）、BEP-0010（扩展协议）
 */

public enum PeerMessageTypeEnum {
    /**
     * 0 - choke：阻塞（对端告知“不再向我发送数据”）
     */
    /**
     * 0 - choke：阻塞（对端告知“不再向我发送数据”）
     */
    CHOKE((byte) 0, "阻塞", "choke"),

    /**
     * 1 - unchoke：解除阻塞（对端告知“可以向我发送数据”）
     */
    UNCHOKE((byte) 1, "解除阻塞", "unchoke"),

    /**
     * 2 - interested：感兴趣（告知对端“我需要你拥有的分片”）
     */
    INTERESTED((byte) 2, "感兴趣", "interested"),

    /**
     * 3 - not interested：不感兴趣（告知对端“我不需要你拥有的分片”）
     */
    NOT_INTERESTED((byte) 3, "不感兴趣", "not interested"),

    /**
     * 4 - have：拥有分片（告知对端“我已获取某个分片”）
     * 消息体含 4 字节分片索引（大端整数）
     */
    HAVE((byte) 4, "拥有分片", "have"),

    /**
     * 5 - bitfield：位域（连接建立时发送，告知对端“我拥有的所有分片”）
     * 消息体为位域字节数组（每 bit 代表一个分片，1=拥有，0=未拥有）
     */
    BITFIELD((byte) 5, "位域", "bitfield"),

    /**
     * 6 - request：请求分片（向对端请求某个分片的块数据）
     * 消息体含 4 字节分片索引 + 4 字节块偏移 + 4 字节块长度
     */
    REQUEST((byte) 6, "请求分片块", "request"),

    /**
     * 7 - piece：分片块数据（响应 request，发送分片的块数据）
     * 消息体含 4 字节分片索引 + 4 字节块偏移 + 块数据
     */
    PIECE((byte) 7, "分片块数据", "piece"),

    /**
     * 8 - cancel：取消请求（告知对端“取消之前的某个分片块请求”）
     * 消息体格式同 request（分片索引 + 块偏移 + 块长度）
     */
    CANCEL((byte) 8, "取消请求", "cancel"),

    /**
     * 9 - port：DHT 端口（告知对端“我的 DHT 监听端口”）
     * 消息体含 2 字节端口号（大端整数）
     */
    PORT((byte) 9, "DHT 端口通知", "port"),

    /**
     * 13 - suggest：推荐分片（告知对端“优先向我发送该分片”，BEP-0011 扩展）
     * 消息体含 4 字节分片索引
     */
    SUGGEST((byte) 13, "推荐分片", "suggest"),

    /**
     * 14 - have all：拥有全部分片（告知对端“我已获取所有分片”，BEP-0023 扩展）
     * 无消息体
     */
    HAVE_ALL((byte) 14, "拥有全部分片", "have all"),

    /**
     * 15 - have none：无分片（告知对端“我未获取任何分片”，BEP-0023 扩展）
     * 无消息体
     */
    HAVE_NONE((byte) 15, "无分片", "have none"),

    /**
     * 16 - reject：拒绝请求（拒绝对端的分片块请求，BEP-0023 扩展）
     * 消息体格式同 request（分片索引 + 块偏移 + 块长度）
     */
    REJECT((byte) 16, "拒绝分片请求", "reject"),

    /**
     * 17 - allowed fast：快速允许（对端告知“我允许你快速下载该分片”，BEP-0006 扩展）
     * 消息体含 4 字节分片索引
     */
    ALLOWED_FAST((byte) 17, "快速允许下载", "allowed fast"),

    /**
     * 20 - metadata extension：元数据扩展消息（BEP-0009 + BEP-0010 扩展）
     * 用于传输种子元数据（请求/响应/拒绝），消息体为扩展协议格式
     */
    METADATA_EXTENSION((byte) 20, "元数据扩展消息", "metadata extension"),


    CONNECT((byte) 96, "连接", "connect"),
    HandShake((byte) 97, "握手", "handShake"),

    KEEP_ALIVE((byte) 98, "心跳", "heartBeat"),
    DISCONNECT((byte) 101, "断开连接", "disconnect"),

    /**
     *
     * 暂不支持该消息类型，用于扩展协议消息的兼容性
     */
    UNRECOGNIZED((byte) 99, "未识别的消息类型", "unrecognized");

    /**
     * 消息类型值（协议规定的整数标识）
     */
    private final byte type;

    /**
     * 中文描述（便于日志输出和调试）
     */
    private final String chineseDesc;

    /**
     * 英文名称（协议标准名称，便于对接文档）
     */
    private final String englishName;

    // 构造器
    PeerMessageTypeEnum(byte type, String chineseDesc, String englishName) {
        this.type = type;
        this.chineseDesc = chineseDesc;
        this.englishName = englishName;
    }

    // ==================== 工具方法（提高开发效率）====================

    /**
     * 根据类型值获取枚举（用于消息解析时快速匹配）
     *
     * @param type 协议规定的消息类型值
     * @return 对应的枚举，无匹配时返回 null
     */
    public static PeerMessageTypeEnum getByType(byte type) {
        for (PeerMessageTypeEnum enumItem : values()) {
            if (Objects.equals(enumItem.type, type)) {
                return enumItem;
            }
        }
        return UNRECOGNIZED;
    }

    /**
     * 根据类型值获取枚举（无匹配时抛出异常，强制校验合法类型）
     *
     * @param type 协议规定的消息类型值
     * @return 对应的枚举
     * @throws IllegalArgumentException 无匹配的类型值时抛出
     */
    public static PeerMessageTypeEnum getByTypeOrThrow(byte type) {
        PeerMessageTypeEnum enumItem = getByType(type);
        if (enumItem == null) {
            throw new IllegalArgumentException("不支持的 BitTorrent 消息类型：" + type);
        }
        return enumItem;
    }

    // ==================== getter 方法 ====================
    public byte getType() {
        return type;
    }

    public String getChineseDesc() {
        return chineseDesc;
    }

    public String getEnglishName() {
        return englishName;
    }

    /**
     * 重写 toString，便于日志输出（示例：CHOKE(0) - 阻塞）
     */
    @Override
    public String toString() {
        return String.format("%s(%d) - %s", name(), type, chineseDesc);
    }
}
