package bencode;

import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Slf4j
public class BEncodeParserTest {






    @Test
    public void metadatarequest01() {
        String hex = "64363a61646465643633363a200141d00008d92e0000000000000001c8d520014450815c7100b3fbd8bd492bf833a167383a6164646564362e66323a101065";

        BEncodeElement decode = BEncodeParser.decode(ByteUtils.hex2Bytes(hex));
        log.info(decode.toString());


    }

    @Test
    public void metadatarequest02() {
        String hex = "64383a6d73675f74797065693065353a706965636569306565";

        BEncodeElement decode = BEncodeParser.decode(ByteUtils.hex2Bytes(hex));
        log.info(decode.toString());


    }

    @Test
    public void HaveAllPortTest() {
        String hex = "64313a65693165343a6970763631363a200141d00008d92e0000000000000001313a6d6431313a75745f6d65746164617461693365363a75745f7065786931656531333a6d657461646174615f73697a6569343730393965313a7069353134313365343a72657171693531326531313a75706c6f61645f6f6e6c79693165313a7631373a5472616e736d697373696f6e20322e393265000000010e0000000309c8d5";
        BEncodeElement decode = BEncodeParser.decode(ByteUtils.hex2Bytes(hex));
        log.info(decode.toString());
    }

    @Test
    public void HaveNoNoneExtended() {
        String hex = "64313a65693065313a6d6431313a75745f6d65746164617461693365363a75745f7065786931656531333a6d657461646174615f73697a6569343730393965313a7069353134313365343a72657171693531326531313a75706c6f61645f6f6e6c79693065313a7631383a5472616e736d697373696f6e20342e302e36363a796f7572697031363a200141d00008d92e000000000000000165000000010f00000082140164353a6164646564363a713af5f7c8d5373a61646465642e66313a14363a61646465643637323a200141d00008d92e0000000000000001c8d520014450815c7100b3fbd8bd492bf833a16724088360be01ebc00000000000000001c8d52606608010010014c766f45aac4d72a0d0d4383a6164646564362e66343a1212141065";
        BEncodeElement decode = BEncodeParser.decode(ByteUtils.hex2Bytes(hex));
        log.info(decode.toString());
    }

    @Test
    public void utp() {
        String hex = "64353a6164646564363a713af5f7c8d5373a61646465642e66313a14363a61646465643637323a200141d00008d92e0000000000000001c8d520014450815c7100b3fbd8bd492bf833a16724088360be01ebc00000000000000001c8d52606608010010014c766f45aac4d72a0d0d4383a6164646564362e66343a1212141065";
        BEncodeElement decode = BEncodeParser.decode(ByteUtils.hex2Bytes(hex));
        log.info(decode.toString());
    }

    @Test
    public void utp2() {
        String hex = "64353a616464656431383a0ed5018fc8d5575f9ee1d4728ea391c0ecc9373a61646465642e66333a040606363a61646465643635343a24088360be01ebc00000000000000001c8d5240e039048323f1089579f77cda71cdbc8d5240e03b74e2ec3f00000000000000001c8d5383a6164646564362e66333a04040465";
        BEncodeElement decode = BEncodeParser.decode(ByteUtils.hex2Bytes(hex));
        log.info(decode.toString());
    }

    @Test
    public void testBitTorrentHex() {
        String bitTorrent = "BitTorrent protocol";

        byte[] bytes = bitTorrent.getBytes();

        log.info(ByteUtils.bytes2HexString(bytes));
    }

    @Test
    public void testAll() {
        try {
            // 测试解码
            testDecoding();
            log.info("=== 解码测试通过 ===");

            // 测试编码
            testEncoding();
            log.info("=== 编码测试通过 ===");

            testEncodingAndDecoding();
            log.info("=== 编解码测试通过 ===");

            // 测试完整流程
            testRoundTrip();
            log.info("=== 完整流程测试通过 ===");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Test
    public void testEncodingAndDecoding() {
        assert Arrays.equals(BEncodeParser.decode("4:spam".getBytes()).getData(), "4:spam".getBytes());
        assert Arrays.equals(BEncodeParser.decode("12:spamspamspam".getBytes()).getData(), "12:spamspamspam".getBytes());
        assert Arrays.equals(BEncodeParser.decode("0:".getBytes()).getData(), "0:".getBytes());


        assert Arrays.equals(BEncodeParser.decode("i42e".getBytes()).getData(), "i42e".getBytes());
        assert Arrays.equals(BEncodeParser.decode("i-123e".getBytes()).getData(), "i-123e".getBytes());
        assert Arrays.equals(BEncodeParser.decode("i0e".getBytes()).getData(), "i0e".getBytes());


        BEncodeElement decode = BEncodeParser.decode("l4:spam4:eggse".getBytes());
        assert Arrays.equals(decode.getData(), "l4:spam4:eggse".getBytes());


        BEncodeElement decode1 = BEncodeParser.decode("li1ei2ee".getBytes());
        assert Arrays.equals(decode1.getData(), "li1ei2ee".getBytes());


        // 测试字典
        BEncodeElement decode2 = BEncodeParser.decode("d3:cow3:moo4:spam4:eggse".getBytes());

        assert Arrays.equals(decode2.getData(), "d3:cow3:moo4:spam4:eggse".getBytes());


        // 测试嵌套结构
        BEncodeElement decode3 = BEncodeParser.decode("d4:listli1ei2ee6:numberi42e4:text4:teste".getBytes());
        assert Arrays.equals(decode3.getData(), "d4:listli1ei2ee6:numberi42e4:text4:teste".getBytes());

    }

    @Test
    public void testDecoding() throws IOException {
        // 测试字符串

        assert BEncodeParser.decode("4:spam".getBytes()).equals("spam");
        assert BEncodeParser.decode("12:spamspamspam".getBytes()).equals("spamspamspam");
        assert BEncodeParser.decode("0:".getBytes()).equals("");

        // 测试整数
        assert BEncodeParser.decode("i42e".getBytes()).equals(42L);
        assert BEncodeParser.decode("i-123e".getBytes()).equals(-123L);
        assert BEncodeParser.decode("i0e".getBytes()).equals(0L);

        // 测试列表
        BEncodeElement decode = BEncodeParser.decode("l4:spam4:eggse".getBytes());
        assert decode.equals(List.of("spam", "eggs"));

        BEncodeElement decode1 = BEncodeParser.decode("li1ei2ee".getBytes());
        assert decode1.equals(List.of(1L, 2L));

        // 测试字典
        BEncodeElement decode2 = BEncodeParser.decode("d3:cow3:moo4:spam4:eggse".getBytes());
        if (decode2 instanceof DictBEncodeElement dictBEncodeElement) {
            assert dictBEncodeElement.get("cow").equals("moo");
            assert dictBEncodeElement.get("spam").equals("eggs");
        }


        // 测试嵌套结构
        BEncodeElement decode3 = BEncodeParser.decode("d4:listli1ei2ee6:numberi42e4:text4:teste".getBytes());
        if (decode3 instanceof DictBEncodeElement dictBEncodeElement) {
            assert dictBEncodeElement.get("list").equals(List.of(1L, 2L));
            assert dictBEncodeElement.get("number").equals(42L);
            assert dictBEncodeElement.get("text").equals("test");
        }
    }

    @Test
    public void testEncoding() throws IOException {
        // 测试字符串编码
        assert new String(BEncodeParser.encode("spam")).equals("4:spam");
        assert new String(BEncodeParser.encode("")).equals("0:");

        // 测试整数编码
        assert new String(BEncodeParser.encode(42)).equals("i42e");
        assert new String(BEncodeParser.encode(-123)).equals("i-123e");
        assert new String(BEncodeParser.encode(0)).equals("i0e");

        // 测试列表编码
        assert new String(BEncodeParser.encode(List.of("spam", "eggs"))).equals("l4:spam4:eggse");
        assert new String(BEncodeParser.encode(List.of(1, 2))).equals("li1ei2ee");

        // 测试字典编码
        Map<String, Object> dict = Map.of("cow", "moo", "spam", "eggs");
        byte[] encoded = BEncodeParser.encode(dict);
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
                "listMap", List.of(Map.of(
                        "inner", "value1",
                        "count", 997L
                ), Map.of(
                        "inner", "value2",
                        "count", 998L
                ), Map.of(
                        "inner", "value3",
                        "count", 999L
                )),
                "nested", Map.of(
                        "inner", "value",
                        "count", 999L
                )
        );

        // 编码
        byte[] encoded = BEncodeParser.encode(complex);

        // 解码
        DictBEncodeElement decoded = (DictBEncodeElement) BEncodeParser.decode(encoded);

        // 验证
        assert BEncodeParser.getString(decoded, "string", StandardCharsets.UTF_8).equals("hello world");
        assert BEncodeParser.getLong(decoded, "number").equals(12345L);
        assert BEncodeParser.getList(decoded, "list").equals(List.of("a", "b", "c"));

        assert BEncodeParser.getDict(decoded, "nested").getString("inner").equals("value");
        assert BEncodeParser.getDict(decoded, "nested").getLong("count").equals(999L);

        log.info("原始数据:");
        BEncodeParser.prettyPrint(complex);
        log.info("\n编码后数据: " + new String(encoded));
        log.info("\n解码后数据:");
        BEncodeParser.prettyPrint(decoded);
    }
}
