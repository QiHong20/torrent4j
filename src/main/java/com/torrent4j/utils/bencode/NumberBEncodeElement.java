package com.torrent4j.utils.bencode;

import lombok.Setter;

/**
 * 数字
 */
public class NumberBEncodeElement extends BEncodeElement {
    @Setter
    private long number;

    public NumberBEncodeElement(byte[] data, long number) {
        super(data);
        this.number = number;
    }

    public long getLong() {
        return number;
    }

    public int getInt() {
        return (int) number;
    }

    @Override
    public String toString() {
        return String.valueOf(number);
    }
}
