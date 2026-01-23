package com.torrent4j.utils;

import java.util.Arrays;


public class BucketSpeedCalculator {
    private final int NUM_BUCKETS;
    private final long BUCKET_DURATION_MS;
    private final long[] buckets; // 每个桶的字节数
    private volatile int currentBucketIndex;
    private volatile long lastBucketTimestamp;

    public BucketSpeedCalculator(long windowMs, long calcIntervalMs) {
        this.NUM_BUCKETS = (int) (windowMs / calcIntervalMs);
        this.BUCKET_DURATION_MS = calcIntervalMs;
        this.buckets = new long[NUM_BUCKETS];
        this.lastBucketTimestamp = System.currentTimeMillis();
    }

    public synchronized void addRecord(long size) {
        if (size <= 0) return;

        long now = System.currentTimeMillis();
        long elapsed = now - lastBucketTimestamp;
        int bucketsToAdvance = (int) (elapsed / BUCKET_DURATION_MS);

        if (bucketsToAdvance >= NUM_BUCKETS) {
            // 全部过期，清空
            Arrays.fill(buckets, 0);
            currentBucketIndex = 0;
        } else {
            // 清空中间过期的桶
            for (int i = 0; i < bucketsToAdvance; i++) {
                currentBucketIndex = (currentBucketIndex + 1) % NUM_BUCKETS;
                buckets[currentBucketIndex] = 0;
            }
        }
        lastBucketTimestamp = now - (elapsed % BUCKET_DURATION_MS);

        // 累加到当前桶
        buckets[currentBucketIndex] += size;
    }

    public long getCurrentSpeed() {
        long total = 0;
        for (long bucket : buckets) {
            total += bucket;
        }
        return total * 1000 / (NUM_BUCKETS * BUCKET_DURATION_MS); // B/s
    }

    public void reset() {
        Arrays.fill(buckets, 0);
    }
}
