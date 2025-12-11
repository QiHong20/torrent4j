package com.torrent4j.utils;

import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * https://www.bittorrent.org/beps/bep_0003.html
 */
@Slf4j
public class BencodingParser {


    @Data
    public static class BEncodeElement {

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


    }

    /**
     * 字典
     */
    public static class DictBEncodeElement extends BEncodeElement {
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
    }

    /**
     * 字符串
     */

    public static class StringBEncodeElement extends BEncodeElement {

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
    }

    /**
     * 数组
     */
    public static class ArrayBEncodeElement extends BEncodeElement {
        @Getter
        @Setter
        private List<BEncodeElement> list;

        public ArrayBEncodeElement(byte[] data, List<BEncodeElement> list) {
            super(data);
            this.list = list;
        }
    }

    /**
     * 数字
     */
    public static class NumberBEncodeElement extends BEncodeElement {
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
    }


    //==============================
    // 解码部分 (Decoding)
    //==============================

    /**
     * 入口
     *
     */

    public static BEncodeElement decode(byte[] data) {
        try {
            ByteArrayInputStream input = new ByteArrayInputStream(data);
            BEncodeElement decode = decode(input);
            //剩余的字节添加至map
            if (input.available() > 0) {
                byte[] restBytes = new byte[input.available()];
                input.read(restBytes);
                decode.setRestBytes(restBytes);
            }
            return decode;
        } catch (Exception e) {
            log.error("解析错误；hex:{}", ByteUtils.bytes2HexString(data));
            throw new RuntimeException(e);
        }
    }

    private static BEncodeElement decode(InputStream input) throws IOException {
        return decodeNext(input);
    }

    /**
     * 入口
     *
     * @param data
     * @return
     */
    public static BEncodeElement decode(String data) {
        return decode(data.getBytes(StandardCharsets.US_ASCII));
    }

    private static BEncodeElement decodeNext(InputStream input) throws IOException {
        input.mark(1);
        int firstByte = input.read();

        if (firstByte == -1) {
            throw new EOFException("Unexpected end of input");
        }

        if (firstByte == 'i') {
            input.reset();
            return decodeInteger(input);
        } else if (firstByte == 'l') {
            input.reset();
            return decodeList(input);
        } else if (firstByte == 'd') {
            input.reset();
            return decodeDictionary(input);
        } else if (Character.isDigit(firstByte)) {
            input.reset();
            return decodeString(input);
        } else {
            throw new IOException("Invalid bencoded data, starts with: " + (char) firstByte);
        }
    }

    private static StringBEncodeElement decodeString(InputStream input) throws IOException {
        ReadStringLengthResult readStringLengthResult = readLength(input);
        int length = readStringLengthResult.getLength();
        byte[] bytes = new byte[length];
        int totalRead = 0;

        while (totalRead < length) {
            int read = input.read(bytes, totalRead, length - totalRead);
            if (read == -1) {
                throw new EOFException("Unexpected end of string");
            }
            totalRead += read;
        }


        byte[] data = readStringLengthResult.getData();
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        byteArrayOutputStream.write(data);
        byteArrayOutputStream.write(bytes);

        return new StringBEncodeElement(byteArrayOutputStream.toByteArray(), bytes);
    }

    private static NumberBEncodeElement decodeInteger(InputStream input) throws IOException {
        // 获取到e前的所有字符串
        ReadUtilResult readUtilResult = readUntil(input, 'e');
        String numberStr = readUtilResult.getString(StandardCharsets.US_ASCII);
        // 验证整数格式
        if (numberStr.startsWith("i-0")) {
            throw new IOException("Invalid integer: -0 is not allowed");
        }
        if (numberStr.startsWith("i0") && numberStr.length() > 2) {
            throw new IOException("Invalid integer: leading zero not allowed");
        }
        long l = Long.parseLong(numberStr.substring(1, numberStr.length()));
        return new NumberBEncodeElement(readUtilResult.getData(), l);
    }

    private static ArrayBEncodeElement decodeList(InputStream input) throws IOException {
        List<BEncodeElement> list = new ArrayList<>();
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        int firstByte = input.read();
        if (firstByte != 'l') {
            throw new IOException("Invalid bencoded data, expected 'l' but got: " + (char) firstByte);
        }
        byteArrayOutputStream.write(firstByte);
        int nextByte;
        while (true) {
            input.mark(1);
            nextByte = input.read();
            if (nextByte == -1) {
                throw new EOFException("Unexpected end of list");
            }
            if (nextByte == 'e') {
                break; // 列表结束
            }
            input.reset();
            list.add(decodeNext(input));
        }

        list.forEach(v -> {
            try {
                byteArrayOutputStream.write(v.getData());
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
        byteArrayOutputStream.write(nextByte);
        return new ArrayBEncodeElement(byteArrayOutputStream.toByteArray(), list);

    }

    private static DictBEncodeElement decodeDictionary(InputStream input) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        int firstByte = input.read();
        if (firstByte != 'd') {
            throw new IOException("Invalid bencoded data, expected 'd' but got: " + (char) firstByte);
        }
        Map<StringBEncodeElement, BEncodeElement> dict = new LinkedHashMap<>();
        byteArrayOutputStream.write(firstByte);
        int nextByte;
        while (true) {
            input.mark(1);
            nextByte = input.read();
            if (nextByte == -1) {
                throw new EOFException("Unexpected end of dictionary");
            }
            if (nextByte == 'e') {
                break; // 字典结束
            }
            input.reset();

            // 键必须是字符串
            BEncodeElement keyObj = decodeNext(input);

            if ((keyObj instanceof StringBEncodeElement stringBEncodeElement)) {
                BEncodeElement value = decodeNext(input);
                dict.put(stringBEncodeElement, value);
            } else {
                throw new IOException("Dictionary keys must be strings");

            }

        }
        dict.forEach((k, v) -> {
            try {
                byteArrayOutputStream.write(k.getData());
                byteArrayOutputStream.write(v.getData());
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });


        byteArrayOutputStream.write(nextByte);
        return new DictBEncodeElement(
                byteArrayOutputStream.toByteArray(),
                dict);
    }

    @Data
    public static class ReadStringLengthResult {
        private byte[] data;
        private int length;
    }


    private static ReadStringLengthResult readLength(InputStream input) throws IOException {
        ReadStringLengthResult readStringLengthResult = new ReadStringLengthResult();

        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        StringBuilder sb = new StringBuilder();
        int b;
        while ((b = input.read()) != ':') {
            byteArrayOutputStream.write(b);
            if (b == -1) {
                throw new EOFException("Unexpected end of length");
            }
            if (!Character.isDigit(b)) {
                throw new IOException("Invalid length format, expected digit, got: " + (char) b);
            }
            sb.append((char) b);
        }
        byteArrayOutputStream.write(b);

        int i = Integer.parseInt(sb.toString());
        readStringLengthResult.setLength(i);
        readStringLengthResult.setData(byteArrayOutputStream.toByteArray());
        return readStringLengthResult;
    }

    @Data
    public static class ReadUtilResult {

        /**
         * 包含endChar 的所有数据
         */
        private byte[] data;

        public String getString(Charset charset) {
            byte[] nodeData = Arrays.copyOfRange(data, 0, data.length - 1);
            return new String(nodeData, charset);
        }

    }

    /**
     * 读取直到指定字符
     *
     * @param input   输入流
     * @param endChar 结束字符
     */
    private static ReadUtilResult readUntil(InputStream input, char endChar) throws IOException {
        ReadUtilResult readUtilResult = new ReadUtilResult();
        int b;
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        while ((b = input.read()) != endChar) {
            if (b == -1) {
                throw new EOFException("Unexpected end of input while looking for: " + endChar);
            }
            baos.write(b);
        }
        baos.write(b);
        readUtilResult.setData(baos.toByteArray());
        return readUtilResult;
    }


    //==============================
    // 编码部分 (Encoding)
    //==============================

    public static byte[] encode(Object obj) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            encode(obj, output);
            return output.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

    }

    public static void encode(Object obj, OutputStream output) throws IOException {
        if (obj == null) {
            throw new RuntimeException("obj 不能为null");
        } else if (obj instanceof String) {
            encodeString((String) obj, output);
        } else if (obj instanceof byte[]) {
            encodeBytes((byte[]) obj, output);
        } else if (obj instanceof Integer) {
            encodeLong(((Integer) obj).longValue(), output);
        } else if (obj instanceof Long) {
            encodeLong((Long) obj, output);
        } else if (obj instanceof List) {
            encodeList((List<?>) obj, output);
        } else if (obj instanceof Map) {
            encodeDictionary((Map<?, ?>) obj, output);
        } else {
            throw new IOException("Unsupported type for bencoding: " + obj.getClass().getSimpleName());
        }
    }

    private static void encodeString(String str, OutputStream output) throws IOException {
        byte[] bytes = str.getBytes(StandardCharsets.US_ASCII);
        encodeBytes(bytes, output);
    }

    private static void encodeBytes(byte[] bytes, OutputStream output) throws IOException {
        output.write(String.valueOf(bytes.length).getBytes(StandardCharsets.US_ASCII));
        output.write(':');
        output.write(bytes);
    }

    private static void encodeLong(long value, OutputStream output) throws IOException {
        // 验证整数规则
        if (value == 0) {
            output.write("i0e".getBytes(StandardCharsets.US_ASCII));
            return;
        }

        output.write('i');
        output.write(String.valueOf(value).getBytes(StandardCharsets.US_ASCII));
        output.write('e');
    }

    private static void encodeList(List<?> list, OutputStream output) throws IOException {
        output.write('l');
        for (Object item : list) {
            encode(item, output);
        }
        output.write('e');
    }

    @SuppressWarnings("unchecked")
    private static void encodeDictionary(Map<?, ?> map, OutputStream output) throws IOException {
        // 验证所有键都是字符串
        for (Object key : map.keySet()) {
            if (!(key instanceof String)) {
                throw new IOException("Dictionary keys must be strings, got: " + key.getClass().getSimpleName());
            }
        }

        // 按键的字节表示排序
        Map<String, Object> stringKeyMap = (Map<String, Object>) map;
        List<String> sortedKeys = new ArrayList<>(stringKeyMap.keySet());
        sortedKeys.sort((a, b) -> {
            byte[] aBytes = a.getBytes(StandardCharsets.US_ASCII);
            byte[] bBytes = b.getBytes(StandardCharsets.US_ASCII);

            for (int i = 0; i < Math.min(aBytes.length, bBytes.length); i++) {
                int cmp = Byte.compare(aBytes[i], bBytes[i]);
                if (cmp != 0) return cmp;
            }
            return Integer.compare(aBytes.length, bBytes.length);
        });

        output.write('d');
        for (String key : sortedKeys) {
            encodeString(key, output);
            encode(map.get(key), output);
        }
        output.write('e');
    }

    //==============================
    // 工具方法
    //==============================

    public static void prettyPrint(Object obj) {
        prettyPrint(obj, 0);
    }

    private static void prettyPrint(Object obj, int indent) {
        String indentStr = "  ".repeat(indent);

        if (obj instanceof String) {
            log.info(indentStr + "\"" + obj + "\"");
        } else if (obj instanceof Long || obj instanceof Integer) {
            log.info(indentStr + obj);
        } else if (obj instanceof List) {
            log.info(indentStr + "[");
            for (Object item : (List<?>) obj) {
                prettyPrint(item, indent + 1);
            }
            log.info(indentStr + "]");
        } else if (obj instanceof Map) {
            log.info(indentStr + "{");
            Map<?, ?> map = (Map<?, ?>) obj;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                System.out.print(indentStr + "  " + entry.getKey() + ": ");
                if (entry.getValue() instanceof String ||
                        entry.getValue() instanceof Long ||
                        entry.getValue() instanceof Integer) {
                    prettyPrint(entry.getValue(), 0);
                } else {
//                    log.info();
                    prettyPrint(entry.getValue(), indent + 2);
                }
            }
            log.info(indentStr + "}");
        }
    }

    public static Integer getInt(DictBEncodeElement bEncodeElement, String property) {
        if (bEncodeElement.get(property) instanceof BencodingParser.NumberBEncodeElement numberBEncodeElement) {
            return numberBEncodeElement.getInt();
        } else {
            return 0;
        }
    }

    public static Long getLong(DictBEncodeElement bEncodeElement, String property) {
        if (bEncodeElement.get(property) instanceof BencodingParser.NumberBEncodeElement numberBEncodeElement) {
            return numberBEncodeElement.getLong();
        } else {
            return 0L;
        }
    }

    public static List<BEncodeElement> getList(DictBEncodeElement bEncodeElement, String property) {
        if (bEncodeElement.get(property) instanceof BencodingParser.ArrayBEncodeElement name) {
            return name.getList();
        } else {
            return new ArrayList<>();
        }
    }


    public static byte[] getBytes(DictBEncodeElement bEncodeElement, String property) {
        if (bEncodeElement.get(property) instanceof BencodingParser.StringBEncodeElement name) {
            return name.getStringBytes();
        } else {
            return null;
        }
    }

    public static String getString(DictBEncodeElement bEncodeElement, String property, Charset charset) {
        if (bEncodeElement.get(property) instanceof BencodingParser.StringBEncodeElement name) {
            return name.getString(StandardCharsets.UTF_8);
        } else {
            return null;
        }
    }

    public static DictBEncodeElement getDict(DictBEncodeElement bEncodeElement, String property) {
        if (bEncodeElement.get(property) instanceof BencodingParser.DictBEncodeElement dictBEncodeElement) {
            return dictBEncodeElement;
        } else {
            return null;
        }
    }
}
