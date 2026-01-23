package com.torrent4j.utils.bencode;

import lombok.Getter;
import lombok.Setter;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 字典
 */
public class DictBEncodeElement extends BEncodeElement {
    @Getter
    @Setter
    private Map<StringBEncodeElement, BEncodeElement> map;
    private Map<String, StringBEncodeElement> keyMap;


    public DictBEncodeElement(byte[] data, Map<StringBEncodeElement, BEncodeElement> map) {
        super(data);
        this.map = map;
        keyMap = new HashMap<>();
        for (Map.Entry<StringBEncodeElement, BEncodeElement> entry : map.entrySet()) {
            keyMap.put(entry.getKey().getString(StandardCharsets.UTF_8), entry.getKey());
        }
    }

    public BEncodeElement get(String key) {
        StringBEncodeElement stringBEncodeElement = keyMap.get(key);
        return map.get(stringBEncodeElement);
    }

    public BEncodeElement get(StringBEncodeElement key) {
        return map.get(key);
    }

    public String getString(String key) {
        StringBEncodeElement stringBEncodeElement = keyMap.get(key);
        BEncodeElement bEncodeElement = map.get(stringBEncodeElement);
        if (bEncodeElement == null) {
            return null;
        }
        if (bEncodeElement instanceof StringBEncodeElement stringBEncodeElement1) {
            return stringBEncodeElement1.getString(StandardCharsets.UTF_8);
        } else {
            throw new RuntimeException("不是字符串");
        }
    }

    public Long getLong(String key) {
        StringBEncodeElement stringBEncodeElement = keyMap.get(key);
        BEncodeElement bEncodeElement = map.get(stringBEncodeElement);
        if (bEncodeElement == null) {
            return null;
        }
        if (bEncodeElement instanceof NumberBEncodeElement stringBEncodeElement1) {
            return stringBEncodeElement1.getLong();
        } else {
            throw new RuntimeException("不是long");
        }
    }

    public Integer getInteger(String key) {
        StringBEncodeElement stringBEncodeElement = keyMap.get(key);
        BEncodeElement bEncodeElement = map.get(stringBEncodeElement);
        if (bEncodeElement == null) {
            return null;
        }
        if (bEncodeElement instanceof NumberBEncodeElement stringBEncodeElement1) {
            return stringBEncodeElement1.getInt();
        } else {
            throw new RuntimeException("不是Int");
        }
    }

    public byte[] getBytes(String key) {
        StringBEncodeElement stringBEncodeElement = keyMap.get(key);
        BEncodeElement bEncodeElement = map.get(stringBEncodeElement);
        if (bEncodeElement == null) {
            return null;
        }
        if (bEncodeElement instanceof StringBEncodeElement stringBEncodeElement1) {
            return stringBEncodeElement1.getStringBytes();
        } else {
            throw new RuntimeException("不是String");
        }
    }

    public DictBEncodeElement getDict(String key) {
        StringBEncodeElement stringBEncodeElement = keyMap.get(key);
        BEncodeElement bEncodeElement = map.get(stringBEncodeElement);
        if (bEncodeElement == null) {
            return null;
        }
        if (bEncodeElement instanceof DictBEncodeElement dictBEncodeElement) {
            return dictBEncodeElement;
        } else {
            throw new RuntimeException("不是Dict");
        }
    }

    public boolean containsKey(String key) {
        return keyMap.containsKey(key);
    }

    @Override
    public String toString() {
        StringBuilder stringBuilder = new StringBuilder();

        stringBuilder.append("{");

        boolean isFirst = true;
        for (String key : keyMap.keySet()) {
            if (!isFirst) {
                stringBuilder.append(",");
            }
            stringBuilder.append(key);
            stringBuilder.append(":");
            stringBuilder.append(map.get(keyMap.get(key)).toString());

            isFirst = false;
        }
        stringBuilder.append("}");

        return stringBuilder.toString();
    }


    public Set<StringBEncodeElement> keySet() {
        return map.keySet();
    }
}
