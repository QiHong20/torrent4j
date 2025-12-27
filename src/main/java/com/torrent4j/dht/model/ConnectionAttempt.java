package com.torrent4j.dht.model;

import com.torrent4j.enums.ConnectionMode;
import lombok.Getter;

/**
 * 连接尝试记录 key
 */
public class ConnectionAttempt {
    @Getter
    private final ConnectionMode mode;
    @Getter
    private final boolean encrypted;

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
