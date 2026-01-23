package com.torrent4j.model;

import lombok.Data;

@Data
public class MetadataExtendInfo {
    /**
     * peer发来的metadata 扩展握手的子类型
     */
    private int utMetadata = 0;
    /**
     * peer发来的pex扩展握手的子类型
     */
    private Integer utPex = null;

    private int reqq = 10;

    private int metadataSize = 0;

    private String v;


    private int e = 0;
}
