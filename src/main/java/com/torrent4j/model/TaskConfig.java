package com.torrent4j.model;

import com.torrent4j.enums.FilePriority;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.util.HashMap;
import java.util.Map;

@Data
public class TaskConfig {
    /**
     * 文件优先级
     */
    private Map<Integer, FilePriority> filePriorities = new HashMap<>();


    private FilePriority defaultFilePriority=FilePriority.TWO;

    public void setFilePriority(int index, FilePriority priority) {
        filePriorities.put(index, priority);
    }

}
