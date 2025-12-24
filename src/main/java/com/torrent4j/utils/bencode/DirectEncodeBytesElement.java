package com.torrent4j.utils.bencode;

import lombok.Getter;

public class DirectEncodeBytesElement {
    @Getter
    private final byte[] bytes;

    public DirectEncodeBytesElement(byte[] bytes) {
        this.bytes = bytes;
    }
}
