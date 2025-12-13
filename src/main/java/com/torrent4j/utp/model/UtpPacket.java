package com.torrent4j.utp.model;

import lombok.Data;

import java.net.InetSocketAddress;
import java.nio.ByteBuffer;

/**
 * utp 数据包<br>
 * <a href="https://www.bittorrent.org/beps/bep_0029.html">参考资料</a>
 */
@Data
public class UtpPacket {
    /**
     * 类型 4bit
     *
     * @see PacketType
     */
    private PacketType type;       // 4bit 类型
    /**
     * 版本 4bit
     */
    private byte ver = 1;      // 4bit 版本（固定 1）
    /**
     * 扩展 8bit
     */
    private byte extension = 0;    // 8bit 扩展（默认 0）
    /**
     * 连接id 16bit
     */
    private short connectionId;
    /**
     * 时间戳 32bit
     * 32 bit  四字节
     */
    private int timestampMicroseconds;
    /**
     * 时间戳差 32bit
     */
    private int timestampDifferenceMicroseconds;
    /**
     * 窗口大小 32bit
     */
    private short wndSize;
    /**
     * 发送序列号 16bit
     */
    private short seqNr;
    /**
     * 接收序列号 16bit
     */
    private short ackNr;             // 32bit 确认序列号

    private byte[] data;           // 负载数据



    // 包类型（BEP-0029 定义）
    public enum PacketType {
        ST_DATA(0),
        ST_FIN(1),
        ST_STATE(2),
        ST_RESET(3),
        ST_SYN(4);
        private final int code;

        PacketType(int code) {
            this.code = code;
        }

        public static PacketType fromCode(int code) {
            for (PacketType type : values()) {
                if (type.code == code) return type;
            }
            throw new IllegalArgumentException("无效 UTP 包类型：" + code);
        }
    }


    // 序列化：UTP 包 → 字节数组（用于 Netty 发送）
    public byte[] serialize() {
        // UTP 头长度：4+4+8+16+32+32+32+16+16 = 160bit = 20字节
        int headerLength = 20;
        int totalLength = headerLength + (data == null ? 0 : data.length);
        ByteBuffer buffer = ByteBuffer.allocate(totalLength);

        // 1. type(4bit) + version(4bit) → 1字节
        byte typeVersion = (byte) ((type.code << 4) | (ver & 0x0F));
        buffer.put(typeVersion);

        // 2. extension(8bit)
        buffer.put(extension);


        buffer.putShort(connectionId);


        buffer.putInt(timestampMicroseconds);
        buffer.putInt(timestampDifferenceMicroseconds);
        buffer.putInt(wndSize);
        buffer.putShort(seqNr);
        buffer.putShort(ackNr);


        // 8. data(可变长度)
        if (data != null && data.length > 0) {
            buffer.put(data);
        }

        return buffer.array();
    }

    // 反序列化：字节数组 → UTP 包（用于 Netty 接收）
    public static UtpPacket deserialize(byte[] bytes) {
        if (bytes.length < 20) {
            throw new IllegalArgumentException("UTP 包长度不足 20 字节（头长度）");
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        UtpPacket packet = new UtpPacket();

        // 1. type + version
        byte typeVersion = buffer.get();
        packet.setType(PacketType.fromCode((typeVersion >> 4) & 0x0F));
        packet.setVer((byte) (typeVersion & 0x0F));

        // 2. extension
        packet.setExtension(buffer.get());

        packet.setConnectionId(buffer.getShort());
        packet.setTimestampMicroseconds(buffer.getInt());
        packet.setTimestampDifferenceMicroseconds(buffer.getInt());
        packet.setWndSize(buffer.getShort());
        packet.setSeqNr(buffer.getShort());
        packet.setAckNr(buffer.getShort());

        // 8. data
        int dataLength = bytes.length - 20;
        if (dataLength > 0) {
            byte[] data = new byte[dataLength];
            buffer.get(data);
            packet.setData(data);
        }

        return packet;
    }

}
