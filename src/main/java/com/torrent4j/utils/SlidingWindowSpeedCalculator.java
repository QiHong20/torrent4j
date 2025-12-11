package com.torrent4j.utils;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * 滑动窗口速度计算器（线程安全，支持高并发）
 */
public class SlidingWindowSpeedCalculator {
    // 核心参数（可根据场景调整）
    private final long WINDOW_MS; // 滑动窗口大小（2秒）
    private final long CALC_INTERVAL_MS; // 计算频率（100ms一次）

    // 存储窗口内的传输记录：时间戳（ms）+ 数据大小（B）
    private final ConcurrentLinkedQueue<SpeedRecord> recordQueue = new ConcurrentLinkedQueue<>();
    private volatile long currentSpeed = 0; // 当前速度（B/s）
    private volatile long lastCalcTimestamp = System.currentTimeMillis();

    // 传输记录内部类
    private static class SpeedRecord {
        long timestamp;
        long size;

        SpeedRecord(long timestamp, long size) {
            this.timestamp = timestamp;
            this.size = size;
        }
    }

    /**
     *
     * @param WINDOW_MS        滑动窗口大小（2秒）
     * @param CALC_INTERVAL_MS 计算频率（100ms一次）
     */
    public SlidingWindowSpeedCalculator(long WINDOW_MS, long CALC_INTERVAL_MS) {
        this.WINDOW_MS = WINDOW_MS;
        this.CALC_INTERVAL_MS = CALC_INTERVAL_MS;
    }

    /**
     * 新增传输记录（如接收一个Block后调用）
     *
     * @param size 数据大小（字节）
     */
    public void addRecord(long size) {
        if (size <= 0) return;
        recordQueue.offer(new SpeedRecord(System.currentTimeMillis(), size));
        // 清理过期记录（避免队列过大）
        cleanExpiredRecords();
        // 按需计算速度（避免频繁计算）
        calcSpeedIfNeeded();
    }

    /**
     * 清理窗口外的过期记录
     */
    private void cleanExpiredRecords() {
        long currentTime = System.currentTimeMillis();
        // 队列有序，从头部移除过期记录
        while (!recordQueue.isEmpty()) {
            SpeedRecord record = recordQueue.peek();
            if (currentTime - record.timestamp > WINDOW_MS) {
                recordQueue.poll();
            } else {
                break; // 头部未过期，后续均未过期
            }
        }
    }


    /**
     * 按需计算速度（间隔CALC_INTERVAL_MS才计算一次）
     */
    private void calcSpeedIfNeeded() {
        long currentTime = System.currentTimeMillis();
        if (needCalc(currentTime)) {
            return;
        }

        // 重新清理+计算
        cleanExpiredRecords();
        long totalSize = 0;
        for (SpeedRecord record : recordQueue) {
            totalSize += record.size;
        }

        // 速度 = 总大小 / 窗口大小（转为B/s）
        currentSpeed = totalSize * 1000 / WINDOW_MS;
        lastCalcTimestamp = currentTime;
    }

    private boolean needCalc(long currentTime) {
        return currentTime - lastCalcTimestamp < CALC_INTERVAL_MS;
    }

    public boolean needCalc() {
        return needCalc(System.currentTimeMillis());
    }

    /**
     * 获取当前速度（B/s）
     */
    public long getCurrentSpeed() {
        cleanExpiredRecords(); // 读取前确保数据新鲜
        return currentSpeed;
    }

    /**
     * 获取格式化后的速度（如 "1.23 MB/s" 或 "512 KB/s"）
     */
    public String getFormattedSpeed() {
        long speed = getCurrentSpeed();
        if (speed < 1024) {
            return String.format("%d B/s", speed);
        } else if (speed < 1024 * 1024) {
            return String.format("%.2f KB/s", speed / 1024.0);
        } else {
            return String.format("%.2f MB/s", speed / (1024.0 * 1024.0));
        }
    }

    /**
     * 重置计算器（如任务暂停、取消时）
     */
    public void reset() {
        recordQueue.clear();
        currentSpeed = 0;
        lastCalcTimestamp = System.currentTimeMillis();
    }
}
