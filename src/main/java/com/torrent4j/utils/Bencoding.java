//package com.torrent4j.utils;
//
//import lombok.extern.slf4j.Slf4j;
//
//import java.io.*;
//import java.nio.charset.Charset;
//import java.nio.charset.StandardCharsets;
//import java.util.ArrayList;
//import java.util.LinkedHashMap;
//import java.util.List;
//import java.util.Map;
//
//@Slf4j
//public class Bencoding {
//
//    //==============================
//    // 解码部分 (Decoding)
//    //==============================
//
//    public static Object decode(byte[] data) {
//        try {
//            ByteArrayInputStream input = new ByteArrayInputStream(data);
//            Object decode = decode(input);
//            //剩余的字节添加至map
//            if (decode instanceof Map map) {
//                if (input.available() > 0) {
//                    byte[] restBytes = new byte[input.available()];
//                    input.read(restBytes);
//                    map.put("restBytes", restBytes);
//                }
//            }
//
//
//            return decode;
//        } catch (Exception e) {
//            throw new RuntimeException(e);
//        }
//    }
//
//    public static Object decode(String data) {
//        return decode(data.getBytes(StandardCharsets.US_ASCII));
//    }
//
//
//    public static Object decode(InputStream input) throws IOException {
//        return decodeNext(input);
//    }
//
//    private static Object decodeNext(InputStream input) throws IOException {
//        input.mark(1);
//        int firstByte = input.read();
//
//        if (firstByte == -1) {
//            throw new EOFException("Unexpected end of input");
//        }
//
//        if (firstByte == 'i') {
//            return decodeInteger(input);
//        } else if (firstByte == 'l') {
//            return decodeList(input);
//        } else if (firstByte == 'd') {
//            return decodeDictionary(input);
//        } else if (Character.isDigit(firstByte)) {
//            input.reset();
//            return decodeString(input);
//        } else {
//            throw new IOException("Invalid bencoded data, starts with: " + (char) firstByte);
//        }
//    }
//
//    private static byte[] decodeString(InputStream input) throws IOException {
//        int length = readLength(input);
//        byte[] bytes = new byte[length];
//        int totalRead = 0;
//
//        while (totalRead < length) {
//            int read = input.read(bytes, totalRead, length - totalRead);
//            if (read == -1) {
//                throw new EOFException("Unexpected end of string");
//            }
//            totalRead += read;
//        }
//
/// /        return new String(bytes, StandardCharsets.US_ASCII);
//        return bytes;
//    }
//
//    private static Long decodeInteger(InputStream input) throws IOException {
////        expectChar(input, 'i');
//        String numberStr = readUntil(input, 'e');
//
//        // 验证整数格式
//        if (numberStr.startsWith("-0")) {
//            throw new IOException("Invalid integer: -0 is not allowed");
//        }
//        if (numberStr.startsWith("0") && numberStr.length() > 1) {
//            throw new IOException("Invalid integer: leading zero not allowed");
//        }
//
//        return Long.parseLong(numberStr);
//    }
//
//    private static List<Object> decodeList(InputStream input) throws IOException {
////        expectChar(input, 'l');
//        List<Object> list = new ArrayList<>();
//
//        while (true) {
//            input.mark(1);
//            int nextByte = input.read();
//            if (nextByte == -1) {
//                throw new EOFException("Unexpected end of list");
//            }
//            if (nextByte == 'e') {
//                break; // 列表结束
//            }
//            input.reset();
//            list.add(decodeNext(input));
//        }
//
//        return list;
//    }
//
//    private static Map<String, Object> decodeDictionary(InputStream input) throws IOException {
////        expectChar(input, 'd');
//        Map<String, Object> dict = new LinkedHashMap<>();
//
//        while (true) {
//            input.mark(1);
//            int nextByte = input.read();
//            if (nextByte == -1) {
//                throw new EOFException("Unexpected end of dictionary");
//            }
//            if (nextByte == 'e') {
//                break; // 字典结束
//            }
//            input.reset();
//
//            // 键必须是字符串
//            Object keyObj = decodeNext(input);
//            if (keyObj instanceof byte[]) {
//                keyObj = new String((byte[]) keyObj, StandardCharsets.US_ASCII);
//            }
//            if (!(keyObj instanceof String)) {
//                throw new IOException("Dictionary keys must be strings");
//            }
//            String key = (String) keyObj;
//            Object value = decodeNext(input);
//
//            dict.put(key, value);
//        }
//
//        return dict;
//    }
//
//    private static int readLength(InputStream input) throws IOException {
//        StringBuilder sb = new StringBuilder();
//        int b;
//        while ((b = input.read()) != ':') {
//            if (b == -1) {
//                throw new EOFException("Unexpected end of length");
//            }
//            if (!Character.isDigit(b)) {
//                throw new IOException("Invalid length format, expected digit, got: " + (char) b);
//            }
//            sb.append((char) b);
//        }
//        return Integer.parseInt(sb.toString());
//    }
//
//    private static String readUntil(InputStream input, char endChar) throws IOException {
//        StringBuilder sb = new StringBuilder();
//        int b;
//        while ((b = input.read()) != endChar) {
//            if (b == -1) {
//                throw new EOFException("Unexpected end of input while looking for: " + endChar);
//            }
//            sb.append((char) b);
//        }
//        return sb.toString();
//    }
//
//    private static void expectChar(InputStream input, char expected) throws IOException {
//        int b = input.read();
//        if (b == -1) {
//            throw new EOFException("Expected '" + expected + "' but reached end of input");
//        }
//        if ((char) b != expected) {
//            throw new IOException("Expected '" + expected + "' but got: " + (char) b);
//        }
//    }
//
//    //==============================
//    // 编码部分 (Encoding)
//    //==============================
//
//    public static byte[] encode(Object obj) {
//        try {
//            ByteArrayOutputStream output = new ByteArrayOutputStream();
//            encode(obj, output);
//            return output.toByteArray();
//        } catch (Exception e) {
//            throw new RuntimeException(e);
//        }
//
//    }
//
//    public static void encode(Object obj, OutputStream output) throws IOException {
//        if (obj instanceof String) {
//            encodeString((String) obj, output);
//        } else if (obj instanceof byte[]) {
//            encodeBytes((byte[]) obj, output);
//        } else if (obj instanceof Integer) {
//            encodeLong(((Integer) obj).longValue(), output);
//        } else if (obj instanceof Long) {
//            encodeLong((Long) obj, output);
//        } else if (obj instanceof List) {
//            encodeList((List<?>) obj, output);
//        } else if (obj instanceof Map) {
//            encodeDictionary((Map<?, ?>) obj, output);
//        } else {
//            throw new IOException("Unsupported type for bencoding: " + obj.getClass().getSimpleName());
//        }
//    }
//
//    private static void encodeString(String str, OutputStream output) throws IOException {
//        byte[] bytes = str.getBytes(StandardCharsets.US_ASCII);
//        encodeBytes(bytes, output);
//    }
//
//    private static void encodeBytes(byte[] bytes, OutputStream output) throws IOException {
//        output.write(String.valueOf(bytes.length).getBytes(StandardCharsets.US_ASCII));
//        output.write(':');
//        output.write(bytes);
//    }
//
//    private static void encodeLong(long value, OutputStream output) throws IOException {
//        // 验证整数规则
//        if (value == 0) {
//            output.write("i0e".getBytes(StandardCharsets.US_ASCII));
//            return;
//        }
//
//        output.write('i');
//        output.write(String.valueOf(value).getBytes(StandardCharsets.US_ASCII));
//        output.write('e');
//    }
//
//    private static void encodeList(List<?> list, OutputStream output) throws IOException {
//        output.write('l');
//        for (Object item : list) {
//            encode(item, output);
//        }
//        output.write('e');
//    }
//
//    @SuppressWarnings("unchecked")
//    private static void encodeDictionary(Map<?, ?> map, OutputStream output) throws IOException {
//        // 验证所有键都是字符串
//        for (Object key : map.keySet()) {
//            if (!(key instanceof String)) {
//                throw new IOException("Dictionary keys must be strings, got: " + key.getClass().getSimpleName());
//            }
//        }
//
//        // 按键的字节表示排序
//        Map<String, Object> stringKeyMap = (Map<String, Object>) map;
//        List<String> sortedKeys = new ArrayList<>(stringKeyMap.keySet());
//        sortedKeys.sort((a, b) -> {
//            byte[] aBytes = a.getBytes(StandardCharsets.US_ASCII);
//            byte[] bBytes = b.getBytes(StandardCharsets.US_ASCII);
//
//            for (int i = 0; i < Math.min(aBytes.length, bBytes.length); i++) {
//                int cmp = Byte.compare(aBytes[i], bBytes[i]);
//                if (cmp != 0) return cmp;
//            }
//            return Integer.compare(aBytes.length, bBytes.length);
//        });
//
//        output.write('d');
//        for (String key : sortedKeys) {
//            encodeString(key, output);
//            encode(map.get(key), output);
//        }
//        output.write('e');
//    }
//
//    //==============================
//    // 工具方法
//    //==============================
//
//    public static void prettyPrint(Object obj) {
//        prettyPrint(obj, 0);
//    }
//
//    private static void prettyPrint(Object obj, int indent) {
//        String indentStr = "  ".repeat(indent);
//
//        if (obj instanceof String) {
//            log.info(indentStr + "\"" + obj + "\"");
//        } else if (obj instanceof Long || obj instanceof Integer) {
//            log.info(indentStr + obj);
//        } else if (obj instanceof List) {
//            log.info(indentStr + "[");
//            for (Object item : (List<?>) obj) {
//                prettyPrint(item, indent + 1);
//            }
//            log.info(indentStr + "]");
//        } else if (obj instanceof Map) {
//            log.info(indentStr + "{");
//            Map<?, ?> map = (Map<?, ?>) obj;
//            for (Map.Entry<?, ?> entry : map.entrySet()) {
//                System.out.print(indentStr + "  " + entry.getKey() + ": ");
//                if (entry.getValue() instanceof String ||
//                        entry.getValue() instanceof Long ||
//                        entry.getValue() instanceof Integer) {
//                    prettyPrint(entry.getValue(), 0);
//                } else {
////                    log.info();
//                    prettyPrint(entry.getValue(), indent + 2);
//                }
//            }
//            log.info(indentStr + "}");
//        }
//    }
//
//    public static Integer getMapInt(Map map, String property) {
//        Object o = map.get(property);
//        if (o == null) {
//            return null;
//        }
//        return Integer.parseInt(o.toString());
//    }
//
//    public static Long getMapLong(Map map, String property) {
//        Object o = map.get(property);
//        if (o == null) {
//            return null;
//        }
//        return Long.parseLong(o.toString());
//    }
//    public static byte[] getMapBytes(Map map, String property) {
//        Object o = map.get(property);
//        if (o == null) {
//            return null;
//        }
//        return (byte[]) o;
//    }
//
//    public static String getMapString(Map map, String property, Charset charset) {
//        Object o = map.get(property);
//        if (o == null) {
//            return null;
//        }
//        byte[] o1 = (byte[]) o;
//        return new String(o1, charset);
//    }
//}
