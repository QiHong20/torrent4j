package com.torrent4j.utp.model;

import io.netty.util.HashedWheelTimer;
import io.netty.util.Timer;

import java.util.concurrent.TimeUnit;

public class UtpScheduler {
    private static final Timer TIMER = new HashedWheelTimer(); // Netty 高效定时轮

    public static void schedule(Runnable task, long delay, TimeUnit unit) {
        TIMER.newTimeout(timeout -> task.run(), delay, unit);
    }

    // 关闭调度器（程序退出时调用）
    public static void shutdown() {
        TIMER.stop();
    }
}
