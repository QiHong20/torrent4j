package com.torrent4j.utils.bencode;

import lombok.Getter;
import lombok.Setter;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * 字符串
 */

public class StringBEncodeElement extends BEncodeElement {

    @Getter
    @Setter
    private byte[] stringBytes;

    public StringBEncodeElement(byte[] data, byte[] stringBytes) {
        super(data);
        this.stringBytes = stringBytes;
    }

    public String getString(Charset charset) {
        return new String(stringBytes, charset);
    }

    @Override
    public String toString() {
        return getString(StandardCharsets.UTF_8);
    }
}
