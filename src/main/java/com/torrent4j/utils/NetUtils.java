package com.torrent4j.utils;

import io.netty.channel.ChannelHandlerContext;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

@Slf4j
public class NetUtils {

    /**
     * 字符串IP转byte[]（支持IPv4和IPv6）
     *
     * @param ip 字符串格式IP（如192.168.1.1 或 2001:0db8:85a3:0000:0000:8a2e:0370:7334）
     * @return IPv4返回4字节，IPv6返回16字节
     */
    public static byte[] parseIpToBytes(String ip) {
        try {
            InetAddress inetAddress = InetAddress.getByName(ip);
            byte[] addressBytes = inetAddress.getAddress();
            // 验证IP类型（只支持IPv4/IPv6）
            if (addressBytes.length != 4 && addressBytes.length != 16) {
                throw new IllegalArgumentException("不支持的IP类型，仅支持IPv4/IPv6");
            }
            return addressBytes;
        } catch (UnknownHostException e) {
            log.error("IP地址解析失败: {}", ip, e);
            throw new RuntimeException("无效的IP地址: " + ip, e);
        }
    }

    /**
     * 整数端口转2字节byte[]（大端序，符合网络字节序标准）
     *
     * @param port 0-65535的整数端口
     * @return 2字节大端序byte[]
     */
    public static byte[] parsePortToBytes(int port) {
        byte[] portBytes = new byte[2];
        // 大端序：高位字节在前，低位字节在后
        portBytes[0] = (byte) (port >> 8);  // 取高8位
        portBytes[1] = (byte) (port & 0xFF); // 取低8位
        return portBytes;
    }

    public static Integer convertPort(byte[] portByte) {
        return ((portByte[0] & 0xFF) << 8) | (portByte[1] & 0xFF);
    }

    public static String convertIp(byte[] ipByte) {
        if (ipByte.length == 4) {
            return String.format("%d.%d.%d.%d", ipByte[0] & 0xFF, ipByte[1] & 0xFF, ipByte[2] & 0xFF, ipByte[3] & 0xFF);
        } else if (ipByte.length == 16) {
            return String.format("%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x",
                    ipByte[0] & 0xFF, ipByte[1] & 0xFF,  // 第一组(16位)
                    ipByte[2] & 0xFF, ipByte[3] & 0xFF,  // 第二组
                    ipByte[4] & 0xFF, ipByte[5] & 0xFF,  // 第三组
                    ipByte[6] & 0xFF, ipByte[7] & 0xFF,  // 第四组
                    ipByte[8] & 0xFF, ipByte[9] & 0xFF,  // 第五组
                    ipByte[10] & 0xFF, ipByte[11] & 0xFF,  // 第六组
                    ipByte[12] & 0xFF, ipByte[13] & 0xFF,  // 第七组
                    ipByte[14] & 0xFF, ipByte[15] & 0xFF   // 第八组
            );
        } else {
            throw new RuntimeException("未知的ip地址");
        }
    }

    public static boolean equals(String ipPort1, String ipPort2) {
        IpPort ipPortEntity1 = convertIpPort(ipPort1);
        IpPort ipPortEntity2 = convertIpPort(ipPort2);

        return Arrays.equals(ipPortEntity1.getIpBytes(), ipPortEntity2.getIpBytes()) && Arrays.equals(ipPortEntity1.getPortBytes(), ipPortEntity2.getPortBytes());

    }

    public static int getPort(ChannelHandlerContext ctx) {
        if (ctx.channel().remoteAddress() instanceof InetSocketAddress inetSocketAddress) {
           return inetSocketAddress.getPort();
        }
        return 0;
    }

    public static String getIp(ChannelHandlerContext ctx) {
        if (ctx.channel().remoteAddress() instanceof InetSocketAddress inetSocketAddress) {


            return  inetSocketAddress.getAddress().getHostAddress();

        }
        return "";

    }

    public static boolean isIpv4(byte[] ipBytes) {
        return ipBytes.length == 4;
    }

    public static boolean isIpv6(byte[] ipBytes) {
        return ipBytes.length == 16;
    }

    @Data
    public static class IpPort {
        private final String ip;
        private final int port;

        public IpPort(String ip, int port) {
            this.ip = ip;
            this.port = port;
        }

        public String toString() {
            return ip + ":" + port;
        }

        public byte[] getIpBytes() {
            return parseIpToBytes(ip);
        }

        public byte[] getPortBytes() {
            return parsePortToBytes(port);
        }
    }

    public static IpPort convertIpPort(String ipPort) {
        //最后一个冒号分隔兼容ipv6
        // 空值校验
        if (ipPort == null || ipPort.trim().isEmpty()) {
            throw new IllegalArgumentException("IP端口字符串不能为空");
        }

        String trimIpPort = ipPort.trim();
        int lastColonIndex = trimIpPort.lastIndexOf(':');

        // 没有找到冒号，格式错误
        if (lastColonIndex == -1) {
            throw new IllegalArgumentException("IP端口格式错误，缺少端口分隔符: " + ipPort);
        }

        // 提取端口部分并校验
        String portStr = trimIpPort.substring(lastColonIndex + 1);
        int port;
        try {
            port = Integer.parseInt(portStr);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("端口号不是有效数字: " + portStr, e);
        }

        // 校验端口范围
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("端口号超出有效范围(0-65535): " + port);
        }

        // 提取IP部分
        String ip = trimIpPort.substring(0, lastColonIndex);

        // 处理IPv6带[]的情况，例如 [2001:0db8:85a3:0000:0000:8a2e:0370:7334]:8080
        if (ip.startsWith("[") && ip.endsWith("]")) {
            ip = ip.substring(1, ip.length() - 1);
        }

        // 校验IP非空
        if (ip.isEmpty()) {
            throw new IllegalArgumentException("IP地址不能为空: " + ipPort);
        }

        return new IpPort(ip, port);

    }


    public static String convertIpPort(String ip, int port) {
        //ip
        return getRealIp(ip) + ":" + port;
    }

    public static String convertIpPort(byte[] ip, byte[] port) {
        return NetUtils.convertIp(ip) + ":" + NetUtils.convertPort(port);
    }

    private static String getRealIp(String ip) {
        return NetUtils.convertIp(NetUtils.parseIpToBytes(ip));
    }


    public static String convertIpPort(IpPort ipPort) {
        return getRealIp(ipPort.getIp()) + ":" + ipPort.getPort();
    }

}
