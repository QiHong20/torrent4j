package com.torrent4j.utils.bencode;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 数组
 */
public class ArrayBEncodeElement extends BEncodeElement {
    @Getter
    @Setter
    private List<BEncodeElement> list;

    public ArrayBEncodeElement(byte[] data, List<BEncodeElement> list) {
        super(data);
        this.list = list;
    }

    @Override
    public String toString() {
        StringBuilder stringBuilder = new StringBuilder();

        stringBuilder.append("[");

        boolean isFirst = true;
        for (BEncodeElement element : list) {
            stringBuilder.append(element.toString());
            if (!isFirst) {
                stringBuilder.append(",");
            }
            isFirst = false;
        }
        stringBuilder.append("]");

        return stringBuilder.toString();
    }
}
