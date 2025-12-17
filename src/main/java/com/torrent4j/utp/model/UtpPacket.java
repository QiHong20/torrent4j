package com.torrent4j.utp.model;

import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Data;

import java.util.concurrent.atomic.AtomicInteger;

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
     * 发送时间戳 32bit
     * 32 bit  四字节
     */
    private int timestampMicroseconds = (int) (System.nanoTime() / 1000 & 0x0000ffffffffL);
    /**
     * 时间戳差 32bit
     */
    private Integer timestampDifferenceMicroseconds;
    /**
     * 窗口大小 32bit
     */
    private Integer wndSize;
    /**
     * 发送序列号 16bit
     */
    private short seqNr;
    /**
     * 接收序列号 16bit
     */
    private Short ackNr;             // 32bit 确认序列号

    private byte[] data;           // 负载数据

    private AtomicInteger retryCount = new AtomicInteger(0);

    private long lastSendTime = 0L;

    public synchronized boolean canSend() {
        //TODO 通过重试次数及上一次发送时间来判断是否可以发送
        int andIncrement = retryCount.getAndIncrement();
        if (andIncrement <= 0) {
            return true;
        } else {
            if (System.currentTimeMillis() - lastSendTime >= 10 * Math.pow(2, andIncrement) * 1000) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString() {
        return "UtpPacket{" +
                "type=" + type +
                ", seq_nr=" + seqNr +
                ", ack_nr=" + ackNr +
                ", ver=" + ver +
                ", extension=" + extension +
                ", connection_id=" + connectionId +
                ", timestamp_microseconds=" + timestampMicroseconds +
                ", timestamp_difference_microseconds=" + (timestampDifferenceMicroseconds == null ? 0 : timestampDifferenceMicroseconds) +
                ", wnd_size=" + wndSize +

                (data != null && type == PacketType.ST_FIN ? ", data=" + ByteUtils.bytes2HexString(data) : "") +
                '}';
    }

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
    public ByteBuf encode() {
        timestampMicroseconds = (int) (System.nanoTime() / 1000 & 0x0000ffffffffL);

        // UTP 头长度：4+4+8+16+32+32+32+16+16 = 160bit = 20字节
        int headerLength = 20;
        int totalLength = headerLength + (data == null ? 0 : data.length);
        ByteBuf buffer = Unpooled.buffer(totalLength);

        // 1. type(4bit) + version(4bit) → 1字节
        byte typeVersion = (byte) ((type.code << 4) | (ver & 0x0F));
        buffer.writeByte(typeVersion);

        // 2. extension(8bit)
        buffer.writeByte(extension);


        buffer.writeShort(connectionId);


        buffer.writeInt(timestampMicroseconds);
        buffer.writeInt(timestampDifferenceMicroseconds == null ? 0 : timestampDifferenceMicroseconds);
        buffer.writeInt(wndSize);
        buffer.writeShort(seqNr);
        buffer.writeShort(ackNr);


        // 8. data(可变长度)
        if (data != null && data.length > 0) {
            buffer.writeBytes(data);
        }

        return buffer;
    }

    // 反序列化：字节数组 → UTP 包（用于 Netty 接收）
    public static UtpPacket decode(byte[] bytes) {
        if (bytes.length < 20) {
            throw new IllegalArgumentException("UTP 包长度不足 20 字节（头长度）");
        }
        ByteBuf buffer = Unpooled.wrappedBuffer(bytes);
        UtpPacket packet = new UtpPacket();

        // 1. type + version
        byte typeVersion = buffer.readByte();
        packet.setType(PacketType.fromCode((typeVersion >> 4) & 0x0F));
        packet.setVer((byte) (typeVersion & 0x0F));

        // 2. extension
        packet.setExtension(buffer.readByte());

        packet.setConnectionId(buffer.readShort());

        packet.setTimestampMicroseconds(buffer.readInt());
        packet.setTimestampDifferenceMicroseconds(buffer.readInt());
        packet.setWndSize(buffer.readInt());
        packet.setSeqNr(buffer.readShort());
        packet.setAckNr(buffer.readShort());

        // 8. data
        int dataLength = bytes.length - 20;
        if (dataLength > 0) {
            byte[] data = new byte[dataLength];
            buffer.readBytes(data);
            packet.setData(data);
        }

        return packet;
    }


    public static void main(String[] args) {
        System.out.println("原始微秒时间戳：" + (int) (System.nanoTime() / 1000 & 0x0000ffffffffL));
        System.out.println("原始微秒时间戳：" + (int) (System.nanoTime() / 1000 & 0x0000ffffffffL));
        System.out.println("原始微秒时间戳：" + (int) (System.nanoTime() / 1000 & 0x0000ffffffffL));
        System.out.println("原始微秒时间戳：" + (int) (System.nanoTime() / 1000 & 0x0000ffffffffL));
        System.out.println("原始微秒时间戳：" + (int) (System.nanoTime() / 1000 & 0x0000ffffffffL));
        System.out.println("原始微秒时间戳：" + (int) (System.nanoTime() / 1000 & 0x0000ffffffffL));


    }
}
