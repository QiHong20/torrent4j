package com.torrent4j.enums;

import java.util.HashMap;
import java.util.Map;

public enum TorrentStatus {
    // 检查阶段
    CHECKING_FILES(1),          // 检查文件完整性

    DOWNLOADING(4),             // 正在下载数据
    FINISHED(5),                // 下载完成但未做种

    // 做种阶段
    SEEDING(6),                 // 正在做种上传


    PAUSED(9),                  // 用户暂停
    STOPPED(10);                // 错误停止

    private final int value;
    private static final Map<Integer, TorrentStatus> map = new HashMap<>();

    static {
        for (TorrentStatus state : TorrentStatus.values()) {
            map.put(state.value, state);
        }
    }

    TorrentStatus(int value) {
        this.value = value;
    }

    public int getValue() { return value; }

}
