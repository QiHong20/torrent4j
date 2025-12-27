package com.torrent4j.enums;

public enum ServerEncryptionMode {

    /**
     * 必须加密
     */
    ENCRYPTION_ONLY,
    /**
     * 不加密
     */
    NOT_ENCRYPTION,
    /**
     * 加密不加密都行
     */
    WHATEVER;
}
