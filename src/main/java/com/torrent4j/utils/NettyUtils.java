package com.torrent4j.utils;

import io.netty.channel.Channel;
import io.netty.channel.socket.DatagramChannel;
import io.netty.channel.socket.SocketChannel;
import lombok.extern.slf4j.Slf4j;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

@Slf4j
public class NettyUtils {

    public static boolean isTcp(Channel channel) {
        if (channel == null) {
            return false;
        }

        return channel instanceof SocketChannel;
    }

    public static boolean isUdp(Channel channel) {
        if (channel == null) {
            return false;
        }
        return channel instanceof DatagramChannel;
    }

    public static void closeChannel(Channel channel) {
        if (isTcp(channel)) {
            channel.close();
        }
    }

    /**
     * 获取所有可用的组播网卡（启用、有IPv4、非回环）
     */
    public static List<NetworkInterface> getAvailableMulticastInterfaces() {
        List<NetworkInterface> validInterfaces = new ArrayList<>();
        try {
            // 枚举系统所有网卡
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                // 过滤条件1：网卡已启用
                if (!ni.isUp()) {
                    continue;
                }
                // 过滤条件2：支持组播
                if (!ni.supportsMulticast()) {
                    continue;
                }
                // 过滤条件3：非回环网卡（lo/lo0）
                if (ni.isLoopback()) {
                    continue;
                }
                // 过滤条件4：有IPv4地址（LSD用IPv4组播）
                boolean hasIpv4 = false;
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        hasIpv4 = true;
                        break;
                    }
                }
                if (!hasIpv4) {
                    continue;
                }

                // 符合条件的网卡加入列表
                validInterfaces.add(ni);
                log.debug("找到有效网卡：" + ni.getName() + " (" + ni.getDisplayName() + ")");
            }
        } catch (SocketException e) {
            log.error("枚举网卡失败：" + e.getMessage());
        }
        return validInterfaces;
    }

    /**
     * 获取首选网卡（优先级：有线网卡 > 无线网卡 > 其他）
     */
    public static NetworkInterface getPreferredInterface() {
        List<NetworkInterface> validInterfaces = getAvailableMulticastInterfaces();
        if (validInterfaces.isEmpty()) {
            throw new RuntimeException("无可用的组播网卡！");
        }

        // 优先选有线网卡（eth0/ens33/以太网），再选无线网卡（wlan0/wifi）
        for (NetworkInterface ni : validInterfaces) {
            String name = ni.getName().toLowerCase();
            if (name.startsWith("eth") || name.startsWith("ens") || name.contains("ethernet")) {
                return ni;
            }
        }
        for (NetworkInterface ni : validInterfaces) {
            String name = ni.getName().toLowerCase();
            if (name.startsWith("wlan") || name.contains("wifi") || name.contains("wireless")) {
                return ni;
            }
        }

        // 无指定类型，返回第一个
        return validInterfaces.get(0);
    }



}
