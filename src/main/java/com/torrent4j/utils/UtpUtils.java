package com.torrent4j.utils;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class UtpUtils {
    public static int getTimestampMicroseconds() {
        return (int) ((System.nanoTime()) / 1000 & 0x0000ffffffffL);
    }

    public static int getTimestampDifferenceMicroseconds(int packetTimestampMicroseconds) {
        // 1. 本地当前时间戳（微秒）→ 转32位无符号long（避免溢出）
        long localTsUs = (System.nanoTime() / 1000) & 0xFFFFFFFFL;
        // 2. 对方发送的时间戳 → 转32位无符号long（兼容负数的int输入）
        long peerTsUs = packetTimestampMicroseconds & 0xFFFFFFFFL;
//        // 3. 计算32位无符号差值（处理回绕：localTsUs < peerTsUs 时加 2^32）
//        long diffUs = (localTsUs >= peerTsUs)
//                ? (localTsUs - peerTsUs)
//                : (localTsUs + 0x100000000L - peerTsUs);
//        // 4. 转成int（uint32兼容：diffUs 范围 0~2^32-1）
//        return Math.abs((int) diffUs);
        return Math.abs((int) (localTsUs - peerTsUs));

    }

    public static void main(String[] args) throws InterruptedException {
        log.info("min is {},max is {}", Integer.MIN_VALUE, Integer.MAX_VALUE);

        log.info("{}", getTimestampMicroseconds());
        Thread.sleep(1000);
        log.info("{}", getTimestampMicroseconds());
    }

}
