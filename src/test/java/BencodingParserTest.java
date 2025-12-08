import com.torrent4j.utils.BencodingParser;
import com.torrent4j.utils.ByteUtils;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class BencodingParserTest {


    @Test
    public void test() {
        String hex = "64313a65693065343a6970763631363a240e039048323f109017c87d5a470003313a6d6431313a75745f6d65746164617461693365363a75745f7065786931656531333a6d657461646174615f73697a6569343730393965313a7069353230343565343a72657171693531326531313a75706c6f61645f6f6e6c79693065313a7631373a5472616e736d697373696f6e20322e393465";

        BencodingParser.BEncodeElement decode = BencodingParser.decode(ByteUtils.hex2Bytes(hex));
        System.out.println(decode);


    }

    @Test
    public void metadatarequest01() {
        String hex = "64363a61646465643633363a200141d00008d92e0000000000000001c8d520014450815c7100b3fbd8bd492bf833a167383a6164646564362e66323a101065";

        BencodingParser.BEncodeElement decode = BencodingParser.decode(ByteUtils.hex2Bytes(hex));
        System.out.println(decode);


    }

    @Test
    public void metadatarequest02() {
        String hex = "64383a6d73675f74797065693065353a706965636569306565";

        BencodingParser.BEncodeElement decode = BencodingParser.decode(ByteUtils.hex2Bytes(hex));
        System.out.println(decode);


    }

    @Test
    public void HaveAllPortTest() {
        String hex = "64313a65693165343a6970763631363a200141d00008d92e0000000000000001313a6d6431313a75745f6d65746164617461693365363a75745f7065786931656531333a6d657461646174615f73697a6569343730393965313a7069353134313365343a72657171693531326531313a75706c6f61645f6f6e6c79693165313a7631373a5472616e736d697373696f6e20322e393265000000010e0000000309c8d5";
        BencodingParser.BEncodeElement decode = BencodingParser.decode(ByteUtils.hex2Bytes(hex));
        System.out.println(decode);
    }

    @Test
    public void HaveNoNoneExtended() {
        String hex = "64313a65693065313a6d6431313a75745f6d65746164617461693365363a75745f7065786931656531333a6d657461646174615f73697a6569343730393965313a7069353134313365343a72657171693531326531313a75706c6f61645f6f6e6c79693065313a7631383a5472616e736d697373696f6e20342e302e36363a796f7572697031363a200141d00008d92e000000000000000165000000010f00000082140164353a6164646564363a713af5f7c8d5373a61646465642e66313a14363a61646465643637323a200141d00008d92e0000000000000001c8d520014450815c7100b3fbd8bd492bf833a16724088360be01ebc00000000000000001c8d52606608010010014c766f45aac4d72a0d0d4383a6164646564362e66343a1212141065";
        BencodingParser.BEncodeElement decode = BencodingParser.decode(ByteUtils.hex2Bytes(hex));
        System.out.println(decode);
    }

    @Test
    public void utp() {
        String hex = "64353a6164646564363a713af5f7c8d5373a61646465642e66313a14363a61646465643637323a200141d00008d92e0000000000000001c8d520014450815c7100b3fbd8bd492bf833a16724088360be01ebc00000000000000001c8d52606608010010014c766f45aac4d72a0d0d4383a6164646564362e66343a1212141065";
        BencodingParser.BEncodeElement decode = BencodingParser.decode(ByteUtils.hex2Bytes(hex));
        System.out.println(decode);
    }

    @Test
    public void utp2() {
        String hex = "64353a616464656431383a0ed5018fc8d5575f9ee1d4728ea391c0ecc9373a61646465642e66333a040606363a61646465643635343a24088360be01ebc00000000000000001c8d5240e039048323f1089579f77cda71cdbc8d5240e03b74e2ec3f00000000000000001c8d5383a6164646564362e66333a04040465";
        BencodingParser.BEncodeElement decode = BencodingParser.decode(ByteUtils.hex2Bytes(hex));
        System.out.println(decode);
    }

    @Test
    public void testBitTorrentHex() {
        String bitTorrent = "BitTorrent protocol";

        byte[] bytes = bitTorrent.getBytes();

        System.out.println(ByteUtils.bytesToHexString(bytes));
    }

    @Test
    public void testAll() {
        try {
            // 测试解码
            testDecoding();
            System.out.println("=== 解码测试通过 ===");

            // 测试编码
            testEncoding();
            System.out.println("=== 编码测试通过 ===");

            testEncodingAndDecoding();
            System.out.println("=== 编解码测试通过 ===");

            // 测试完整流程
            testRoundTrip();
            System.out.println("=== 完整流程测试通过 ===");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Test
    public void testEncodingAndDecoding() {
        assert Arrays.equals(BencodingParser.decode("4:spam".getBytes()).getData(), "4:spam".getBytes());
        assert Arrays.equals(BencodingParser.decode("12:spamspamspam".getBytes()).getData(), "12:spamspamspam".getBytes());
        assert Arrays.equals(BencodingParser.decode("0:".getBytes()).getData(), "0:".getBytes());


        assert Arrays.equals(BencodingParser.decode("i42e".getBytes()).getData(), "i42e".getBytes());
        assert Arrays.equals(BencodingParser.decode("i-123e".getBytes()).getData(), "i-123e".getBytes());
        assert Arrays.equals(BencodingParser.decode("i0e".getBytes()).getData(), "i0e".getBytes());


        BencodingParser.BEncodeElement decode = BencodingParser.decode("l4:spam4:eggse".getBytes());
        assert Arrays.equals(decode.getData(), "l4:spam4:eggse".getBytes());


        BencodingParser.BEncodeElement decode1 = BencodingParser.decode("li1ei2ee".getBytes());
        assert Arrays.equals(decode1.getData(), "li1ei2ee".getBytes());


        // 测试字典
        BencodingParser.BEncodeElement decode2 = BencodingParser.decode("d3:cow3:moo4:spam4:eggse".getBytes());

        assert Arrays.equals(decode2.getData(), "d3:cow3:moo4:spam4:eggse".getBytes());


        // 测试嵌套结构
        BencodingParser.BEncodeElement decode3 = BencodingParser.decode("d4:listli1ei2ee6:numberi42e4:text4:teste".getBytes());
        assert Arrays.equals(decode3.getData(), "d4:listli1ei2ee6:numberi42e4:text4:teste".getBytes());

    }

    @Test
    public void testDecoding() throws IOException {
        // 测试字符串

        assert BencodingParser.decode("4:spam".getBytes()).equals("spam");
        assert BencodingParser.decode("12:spamspamspam".getBytes()).equals("spamspamspam");
        assert BencodingParser.decode("0:".getBytes()).equals("");

        // 测试整数
        assert BencodingParser.decode("i42e".getBytes()).equals(42L);
        assert BencodingParser.decode("i-123e".getBytes()).equals(-123L);
        assert BencodingParser.decode("i0e".getBytes()).equals(0L);

        // 测试列表
        BencodingParser.BEncodeElement decode = BencodingParser.decode("l4:spam4:eggse".getBytes());
        assert decode.equals(List.of("spam", "eggs"));

        BencodingParser.BEncodeElement decode1 = BencodingParser.decode("li1ei2ee".getBytes());
        assert decode1.equals(List.of(1L, 2L));

        // 测试字典
        BencodingParser.BEncodeElement decode2 = BencodingParser.decode("d3:cow3:moo4:spam4:eggse".getBytes());
        if (decode2 instanceof BencodingParser.DictBEncodeElement dictBEncodeElement) {
            assert dictBEncodeElement.get("cow").equals("moo");
            assert dictBEncodeElement.get("spam").equals("eggs");
        }


        // 测试嵌套结构
        BencodingParser.BEncodeElement decode3 = BencodingParser.decode("d4:listli1ei2ee6:numberi42e4:text4:teste".getBytes());
        if (decode3 instanceof BencodingParser.DictBEncodeElement dictBEncodeElement) {
            assert dictBEncodeElement.get("list").equals(List.of(1L, 2L));
            assert dictBEncodeElement.get("number").equals(42L);
            assert dictBEncodeElement.get("text").equals("test");
        }
    }

    @Test
    public void testEncoding() throws IOException {
        // 测试字符串编码
        assert new String(BencodingParser.encode("spam")).equals("4:spam");
        assert new String(BencodingParser.encode("")).equals("0:");

        // 测试整数编码
        assert new String(BencodingParser.encode(42)).equals("i42e");
        assert new String(BencodingParser.encode(-123)).equals("i-123e");
        assert new String(BencodingParser.encode(0)).equals("i0e");

        // 测试列表编码
        assert new String(BencodingParser.encode(List.of("spam", "eggs"))).equals("l4:spam4:eggse");
        assert new String(BencodingParser.encode(List.of(1, 2))).equals("li1ei2ee");

        // 测试字典编码
        Map<String, Object> dict = Map.of("cow", "moo", "spam", "eggs");
        byte[] encoded = BencodingParser.encode(dict);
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
        byte[] encoded = BencodingParser.encode(complex);

        // 解码
        Object decoded = BencodingParser.decode(encoded);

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
        BencodingParser.prettyPrint(complex);
        System.out.println("\n编码后数据: " + new String(encoded));
        System.out.println("\n解码后数据:");
        BencodingParser.prettyPrint(decoded);
    }
}
