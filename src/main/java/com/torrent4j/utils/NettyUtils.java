package com.torrent4j.utils;

import io.netty.channel.Channel;
import io.netty.channel.socket.DatagramChannel;
import io.netty.channel.socket.SocketChannel;

public class NettyUtils {

    public static boolean isTcp(Channel channel) {
        return channel instanceof SocketChannel;
    }
    public static boolean isUdp(Channel channel) {
        return channel instanceof DatagramChannel;
    }
}
