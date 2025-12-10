package com.torrent4j.model;

import lombok.Data;

/**
 * 快速扩展信息
 */
@Data
public class FastExtendedInfo {
    /**
     * 是否有全部
     */
    private Boolean haveAll = false;
    /**
     * 是否没有 任何数据块
     */
    private Boolean haveNone = false;

}
