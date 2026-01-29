package com.torrent4j.model;

import com.torrent4j.enums.FilePriority;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

@Data
public class TaskConfig {
    /**
     * 文件优先级
     */
    private Map<Integer, FilePriority> filePriorities = new HashMap<>();

    /**
     * 是否只获取磁力链接信息
     */
    private boolean onlyFetchMagnet = false;

    private FilePriority defaultFilePriority=FilePriority.TWO;

    public void setFilePriority(int index, FilePriority priority) {
        filePriorities.put(index, priority);
    }

}
