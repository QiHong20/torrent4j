package com.torrent4j.utils;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;

/**
 * UTP 基准延迟（base_delay）计算工具
 * 功能：维护最近2分钟的时间戳差值，计算滑动最小值（base_delay），并推导缓冲延迟（our_delay）
 */
@Slf4j
public class UtpBaseDelayCalculator {
    // 时间窗口：2分钟（单位：毫秒）
    private static final long TIME_WINDOW_MS = 2 * 60 * 1000L;
    // 存储最近2分钟的时间戳差值（元素：[时间戳(ms), 差值(us)]）
    private final ConcurrentLinkedDeque<DelayRecord> delayRecords = new ConcurrentLinkedDeque<>();
    // 基准延迟（base_delay）：最近2分钟内的最小差值（微秒）
    private final AtomicLong baseDelayUs = new AtomicLong(Long.MAX_VALUE);

    /**
     * 延迟记录实体（线程安全）
     */
    private static class DelayRecord {
        // 记录时间（毫秒，System.currentTimeMillis()）
        @Getter
        private final long recordTimeMs;
        // 时间戳差值（微秒，无符号计算后的真实值）
        @Getter
        private final long diffUs;

        public DelayRecord(long recordTimeMs, long diffUs) {
            this.recordTimeMs = recordTimeMs;
            this.diffUs = diffUs;
        }
    }

    /**
     * 添加新的时间戳差值记录
     *
     * @param diffUs 无符号的时间戳差值（微秒，建议用 UtpUtils.toUnsignedInt() 转换后的值）
     */
    public void addDiff(long diffUs) {
        // 1. 清理超过2分钟的旧记录（滑动窗口核心）
        cleanExpiredRecords();

        // 2. 添加新记录（用当前时间戳标记）
        long currentTimeMs = System.currentTimeMillis();
        delayRecords.addLast(new DelayRecord(currentTimeMs, diffUs));

        // 3. 更新基准延迟（取最小值）
        updateBaseDelay();
//        log.debug("添加差值记录：{} 微秒，当前基准延迟：{} 微秒", diffUs, baseDelayUs.get());
    }

    /**
     * 计算当前缓冲延迟（our_delay = 当前差值 - base_delay）
     *
     * @param currentDiffUs 当前数据包的时间戳差值（微秒）
     * @return 缓冲延迟（微秒，可能为负，代表当前延迟低于基准）
     */
    public long calculateOurDelay(long currentDiffUs) {
        long base = baseDelayUs.get();
        // 处理基准延迟未初始化的情况（无记录时默认0）
        if (base == Long.MAX_VALUE) {
            return currentDiffUs;
        }
        return currentDiffUs - base;
    }

    /**
     * 获取当前基准延迟（base_delay）
     *
     * @return 最近2分钟内的最小差值（微秒），无记录时返回0
     */
    public long getBaseDelayUs() {
        long base = baseDelayUs.get();
        return base == Long.MAX_VALUE ? 0 : base;
    }

    /**
     * 清理超过2分钟的过期记录（线程安全）
     */
    private synchronized void cleanExpiredRecords() {
        long expireTimeMs = System.currentTimeMillis() - TIME_WINDOW_MS;
        // 从队首开始清理（队首是最早的记录）
        while (!delayRecords.isEmpty()) {
            DelayRecord firstRecord = delayRecords.getFirst();
            if (firstRecord.getRecordTimeMs() < expireTimeMs) {
                delayRecords.removeFirst();
            } else {
                break; // 后续记录都在时间窗口内，无需继续清理
            }
        }
    }

    /**
     * 更新基准延迟（重新计算所有有效记录的最小值）
     */
    private void updateBaseDelay() {
        if (delayRecords.isEmpty()) {
            baseDelayUs.set(Long.MAX_VALUE);
            return;
        }

        // 遍历所有有效记录，找最小值
        long minDiff = Long.MAX_VALUE;
        for (DelayRecord record : delayRecords) {
            if (record.getDiffUs() < minDiff) {
                minDiff = record.getDiffUs();
            }
        }
        baseDelayUs.set(minDiff);
    }

    /**
     * 清空所有记录（重置基准延迟）
     */
    public void clear() {
        delayRecords.clear();
        baseDelayUs.set(Long.MAX_VALUE);
        log.debug("已清空所有延迟记录，基准延迟重置");
    }

    /**
     * 获取当前窗口内的记录数（调试用）
     */
    public int getRecordCount() {
        return delayRecords.size();
    }

    // ====================== 测试示例 ======================
    public static void main(String[] args) throws InterruptedException {
        UtpBaseDelayCalculator calculator = new UtpBaseDelayCalculator();

        // 模拟添加不同的差值（模拟2分钟内的延迟波动）
        calculator.addDiff(300000); // 300ms
        calculator.addDiff(250000); // 250ms
        calculator.addDiff(200000); // 200ms（最小值，base_delay=200000）
        calculator.addDiff(280000); // 280ms

        // 计算当前缓冲延迟
        long currentDiff = 270000;
        long ourDelay = calculator.calculateOurDelay(currentDiff);
        log.info("当前差值：{} 微秒，基准延迟：{} 微秒，缓冲延迟：{} 微秒",
                currentDiff, calculator.getBaseDelayUs(), ourDelay); // 270000-200000=70000

        // 模拟121秒后添加新记录（旧记录过期）
        Thread.sleep(121 * 1000L);
        calculator.addDiff(180000); // 180ms（新的最小值）
        log.info("过期清理后，基准延迟：{} 微秒", calculator.getBaseDelayUs()); // 180000
    }
}
