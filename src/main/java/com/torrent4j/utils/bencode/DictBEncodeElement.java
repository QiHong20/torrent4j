package com.torrent4j.utils.bencode;

import lombok.Getter;
import lombok.Setter;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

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

    public boolean containsKey(String key) {
        return keyMap.containsKey(key);
    }

    @Override
    public String toString() {
        StringBuilder stringBuilder = new StringBuilder();

        stringBuilder.append("{");

        boolean isFirst = true;
        for (String key : keyMap.keySet()) {
            stringBuilder.append(key);
            stringBuilder.append(":");
            stringBuilder.append(map.get(keyMap.get(key)).toString());
            if (!isFirst) {
                stringBuilder.append(",");
            }
            isFirst = false;
        }
        stringBuilder.append("}");

        return stringBuilder.toString();
    }
}
