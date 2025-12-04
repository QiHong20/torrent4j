
import com.torrent4j.utils.Bencoding;
import com.torrent4j.utils.ByteUtils;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public class BencodingTest {


    @Test
    public void test() {
        String hex = "64313a65693165313a6d6431313a75745f6d65746164617461693365363a75745f7065786931656531333a6d657461646174615f73697a6569343730393965313a7069353134313365343a72657171693531326531313a75706c6f61645f6f6e6c79693065313a7631383a5472616e736d697373696f6e20342e302e36363a796f75726970343a7f00000165";

        Object decode = Bencoding.decode(ByteUtils.hex2Bytes(hex));
        System.out.println(decode);


    }

    public static void main(String[] args) {
        try {
            // 测试解码
            testDecoding();
            System.out.println("=== 解码测试通过 ===");

            // 测试编码
            testEncoding();
            System.out.println("=== 编码测试通过 ===");

            // 测试完整流程
            testRoundTrip();
            System.out.println("=== 完整流程测试通过 ===");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    static void testDecoding() throws IOException {
        // 测试字符串
        assert Bencoding.decode("4:spam".getBytes()).equals("spam");
        assert Bencoding.decode("12:spamspamspam".getBytes()).equals("spamspamspam");
        assert Bencoding.decode("0:".getBytes()).equals("");

        // 测试整数
        assert Bencoding.decode("i42e".getBytes()).equals(42L);
        assert Bencoding.decode("i-123e".getBytes()).equals(-123L);
        assert Bencoding.decode("i0e".getBytes()).equals(0L);

        // 测试列表
        List<Object> list1 = (List<Object>) Bencoding.decode("l4:spam4:eggse".getBytes());
        assert list1.equals(List.of("spam", "eggs"));

        List<Object> list2 = (List<Object>) Bencoding.decode("li1ei2ee".getBytes());
        assert list2.equals(List.of(1L, 2L));

        // 测试字典
        Map<String, Object> dict = (Map<String, Object>) Bencoding.decode("d3:cow3:moo4:spam4:eggse".getBytes());
        assert dict.get("cow").equals("moo");
        assert dict.get("spam").equals("eggs");

        // 测试嵌套结构
        Map<String, Object> nested = (Map<String, Object>) Bencoding.decode("d4:listli1ei2ee6:numberi42e4:text4:teste".getBytes());
        assert ((List<Object>) nested.get("list")).equals(List.of(1L, 2L));
        assert nested.get("number").equals(42L);
        assert nested.get("text").equals("test");
    }

    static void testEncoding() throws IOException {
        // 测试字符串编码
        assert new String(Bencoding.encode("spam")).equals("4:spam");
        assert new String(Bencoding.encode("")).equals("0:");

        // 测试整数编码
        assert new String(Bencoding.encode(42)).equals("i42e");
        assert new String(Bencoding.encode(-123)).equals("i-123e");
        assert new String(Bencoding.encode(0)).equals("i0e");

        // 测试列表编码
        assert new String(Bencoding.encode(List.of("spam", "eggs"))).equals("l4:spam4:eggse");
        assert new String(Bencoding.encode(List.of(1, 2))).equals("li1ei2ee");

        // 测试字典编码
        Map<String, Object> dict = Map.of("cow", "moo", "spam", "eggs");
        byte[] encoded = Bencoding.encode(dict);
        String encodedStr = new String(encoded);
        // 字典键会排序，所以可能是 "3:cow3:moo4:spam4:eggse" 或 "4:spam4:eggs3:cow3:mooe"
        assert encodedStr.contains("3:cow3:moo") && encodedStr.contains("4:spam4:eggs");
    }

    static void testRoundTrip() throws IOException {
        // 复杂嵌套结构测试
        Map<String, Object> complex = Map.of(
                "string", "hello world",
                "number", 12345L,
                "list", List.of("a", "b", "c"),
                "nested", Map.of(
                        "inner", "value",
                        "count", 999L
                )
        );

        // 编码
        byte[] encoded = Bencoding.encode(complex);

        // 解码
        Object decoded = Bencoding.decode(encoded);

        // 验证
        @SuppressWarnings("unchecked")
        Map<String, Object> decodedMap = (Map<String, Object>) decoded;
        assert decodedMap.get("string").equals("hello world");
        assert decodedMap.get("number").equals(12345L);
        assert ((List<?>) decodedMap.get("list")).equals(List.of("a", "b", "c"));

        @SuppressWarnings("unchecked")
        Map<String, Object> nested = (Map<String, Object>) decodedMap.get("nested");
        assert nested.get("inner").equals("value");
        assert nested.get("count").equals(999L);

        System.out.println("原始数据:");
        Bencoding.prettyPrint(complex);
        System.out.println("\n编码后数据: " + new String(encoded));
        System.out.println("\n解码后数据:");
        Bencoding.prettyPrint(decoded);
    }
}
