package com.torrent4j.model;

import com.torrent4j.enums.ConnectionMode;
import lombok.Getter;
import lombok.Setter;

/**
 * 连接尝试记录 key
 */
public class ConnectionAttempt {
    @Getter
    private final ConnectionMode mode;
    @Getter
    private final boolean encrypted;

    /**
     * 【mse】client 接收packet4 时，前面的packet2 的pad数量是随机的，该字段用于记录pad的数量大小
     */
    @Setter
    @Getter
    private int attemptPacket2Bytes = 0;


    ConnectionAttempt(ConnectionMode mode, boolean encrypted) {
        this.mode = mode;
        this.encrypted = encrypted;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ConnectionAttempt that = (ConnectionAttempt) o;
        return encrypted == that.encrypted && mode == that.mode;
    }

    @Override
    public int hashCode() {
        int result = mode.hashCode();
        result = 31 * result + (encrypted ? 1 : 0);
        return result;
    }
}
