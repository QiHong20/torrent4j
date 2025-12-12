package com.torrent4j.utils.bencode;

import lombok.Data;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Data
public class BEncodeElement {

    /**
     * 数据
     */
    protected byte[] data;
    /**
     * 多余的字节，某些情况下会用到
     */
    protected byte[] restBytes;

    public BEncodeElement(byte[] data) {
        this.data = data;
    }


    public boolean equals(Object o) {
        if (o instanceof String str) {
            if ((this instanceof StringBEncodeElement stringBEncodeElement)) {
                return str.equals(stringBEncodeElement.getString(StandardCharsets.UTF_8));
            } else {
                return false;
            }
        } else if (o instanceof Number number) {
            if ((this instanceof NumberBEncodeElement numberBEncodeElement)) {
                return number.equals(numberBEncodeElement.getLong());
            } else {
                return false;
            }
        } else if (o instanceof List<?> olist) {
            if (this instanceof ArrayBEncodeElement arrayBEncodeElement) {
                for (int i = 0; i < olist.size(); i++) {

                    if (!arrayBEncodeElement.getList().get(i).equals(olist.get(i))) {
                        return false;
                    }
                }
                return true;
            } else {
                return false;
            }

        }
        return super.equals(o);

    }

    /**
     * 长度
     */
    public int getLength() {
        return data.length;
    }

    public String toString() {
        return new String(data, StandardCharsets.UTF_8);
    }


}
