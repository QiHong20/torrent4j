package com.torrent4j.enums;

public enum EncryptionMode {
    /**
     * 头加密或RC4
     */
    PLAINTEXT_ENCRYPTION,
    /**
     * 仅头加密
     */
    PLAINTEXT,
    /**
     * RC4
     */
    ENCRYPTION_ONLY,
    /**
     * 完全不加密
     */
    NOT_ENCRYPTION;
}
