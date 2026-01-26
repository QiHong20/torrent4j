package com.torrent4j.dht.announce;

import lombok.Getter;
import lombok.Setter;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 宣告管理器
 */
public class DhtAnnounceManager {

    private final long MIN_INTERVAL_MS = 30L * 60 * 1000; // 30 分钟

    // Key = infohash (20B) + target IP + port
    // Value = last announce timestamp (ms)
    private final ConcurrentHashMap<AnnounceDht, Long> lastAnnounceTime = new ConcurrentHashMap<>();

    /**
     * 30分钟宣告一次
     *
     * @param infoHash   种子的infoHash
     * @param targetIp   dht node ip
     * @param targetPort dht node port
     */
    public boolean canAnnounce(byte[] infoHash, String targetIp, int targetPort) {
        if (infoHash == null || infoHash.length != 20) {
            throw new IllegalArgumentException("infoHash must be 20 bytes");
        }
        if (targetIp == null || targetIp.isEmpty()) {
            throw new IllegalArgumentException("target IP required");
        }
        if (targetPort <= 0 || targetPort > 65535) {
            throw new IllegalArgumentException("invalid target port");
        }

        AnnounceDht key = new AnnounceDht(infoHash, targetIp, targetPort, false);
        long now = System.currentTimeMillis();

        Long last = lastAnnounceTime.get(key);
        if (last == null || (now - last) >= MIN_INTERVAL_MS) {
            lastAnnounceTime.put(key, now);
            return true;
        }
        return false;
    }

    /**
     * Task stop/cancel时调用
     *
     * @param infoHash 种子的infoHash
     */
    public void clear(byte[] infoHash) {
        lastAnnounceTime.keySet().removeIf(k -> Arrays.equals(k.getInfoHash(), infoHash));
    }

    /**
     * 处理宣告响应
     *
     * @param infoHash
     * @param ip
     * @param port
     */
    public void onAnnouncePeerResponse(byte[] infoHash, String ip, int port) {
        AnnounceDht key = new AnnounceDht(infoHash, ip, port, true);
        long now = System.currentTimeMillis();
        key.setLastAnnounceTime(now);
        lastAnnounceTime.put(key, now);
    }

    public List<AnnounceDht> getInfoHashAnnounceDhtList(byte[] infoHash) {
        return lastAnnounceTime.keySet().stream()
                .filter(AnnounceDht::isSuccess)
                .filter(v -> Arrays.equals(v.getInfoHash(), infoHash)).toList();
    }

    public static class AnnounceDht {
        @Getter
        private final byte[] infoHash;
        @Getter
        private final String ip;
        @Getter
        private final int port;

        @Getter
        private final boolean isSuccess;

        @Getter
        @Setter
        private long lastAnnounceTime;

        public AnnounceDht(byte[] infoHashBytes, String ip, int port, boolean isSuccess) {
            this.infoHash = infoHashBytes;
            this.ip = ip;
            this.port = port;
            this.isSuccess = isSuccess;

        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            AnnounceDht that = (AnnounceDht) o;
            return port == that.port &&
                    Arrays.equals(infoHash, that.infoHash) &&
                    ip.equals(that.ip);
        }

        @Override
        public int hashCode() {
            int result = Arrays.hashCode(infoHash);
            result = 31 * result + ip.hashCode();
            result = 31 * result + port;
            return result;
        }
    }


    /**
     * 关闭资源（如需）
     */
    public void shutdown() {
        lastAnnounceTime.clear();
    }
}
