import com.torrent4j.utils.BencodingParser;
import com.torrent4j.utils.ByteUtils;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class BencodingParserTest {


    @Test
    public void test() {
//        String hex = "64323a6970363a7aee8cb4bd61313a7264323a696432303ae247b2815ec2d846ad42ff439d94846325935722353a6e6f6465733230383ae2463fdbf0a80bee0c8fe4fc597fca67010dce6d5f196a";
        String hex = "c3000000010878e79846bbf379840000449eb2e21b4d8bcc2fc93eef8149954a5ba6364b91191b7d0ee93f38ff9192fd16efb7a203e543c77231e3fcf68f00bb2fc34b065aa245df19eb8ec284a77d1b507b73b37192bc8a6a3d9858260c1c6bfb2d7429bc3ca1d6d01c79372932910c3d3ff20e5224091004829634baab8d9dfed6d0aaf69e8670301cdeaa3e502c272640fa4bedf32432a9fd3eb4e4e04d5d9d02593efc6867faa7b4b8a987d9221953c1a2e90b70d17e7a14e9f8ce79a9429bcd93a2e235e4e673d9275d78033de032e9773a51e91b22179d32be9e978461abb46e1aa9557e4b35ebc3152483232b2fc863325106bd18d74bb28755d6b558710435969b01a9699c46d2638fbbabe4ebdb591619d9e96976d250773d6fe9bcf848d9f6e49e16201a4d9baa8c2ae0f00c2afdb33d926c431db8f44ab5f1192528bca7019a3420ecdf0deb8d52b5b7741580b630a10b9d8b51dd96832c2c33d1e66c24acdefea87eb5af114a6d04f7b18f70a5c4d7b65d6df56dfde17eefb02af89f399d6c650a178b7eb049a8d3760c36d5e7ab8aabff552161d1dbd4d763fbd6434507ccf9f92a91bd54ed8ce308cccd9a0d7e04d8f58700f82955b8538cd011ee0a0eb1d8b02db11f3e39fafa174861fc12734e62f5f9d5a8ce7aa109e5be3c2e31f4d41d7bcb528536e7845a70b8244bd52d1cf8fcb6aef409b46cdb8fd3500b3fa31da493a59df985b75069b8dbea35ad281d96b3fb5cdd64998335554972c3d9d3a0c170b06e1a7bbdb12c43304f006f33720d359a9df35776c0f6ed0deba35ed289f9637d1423bf5c5ec061c2eaa2be6616db1a47353fa8f0b2fb6619a29b24881317b22c359239249f3eedf7b5f7e7225e0f8e5e3ca741b705176bdd29ea8665b50d014a9755ce0d11104c0c0be5d62ed3436067d804f4d1e3e941afd168a6eeaf455732d32b70b49d4aecd8454f05984e70a68e80e1f3f0be13d3abcad3685a13e27f9f536c2b141f7c6f5e3ac66f998fc6f2200f778ae745057cc35bc43e0730c8882901f4443031230d9a3444ba40756e074348019ae16378a490df24508516b0bb89a4ad939feaf7d9452e96b7be30c74b38094494c15cb253e5a01cc3e7593ae58e5928cfad4b1d70ed79d1196e0fe50f5be3037a6ddbfad8998c66cfbf8ff3ed28cd8bb8580951c46f81c0c5993f4aaf9f035036d6141076fd8bf7df295716fc81ceeff9d249be09208ff3e7ea07ee8b485551d212a871740599b03cca8c21489e9463c462f76b02411e7abe50bc44077fa741b2fab100a37b1046a1c212009f6849722d51c3dcead071780fcbf7ba0c3a93b214c8d1fce4d83564498ca703130ed4ba044e39123e38302c3a980bb5ee01cb622c1b2329ec486c8b8e59358813f8e95e02049d90ad0421b916810137d0d0152044686ec8fa146b8828bce5a551086f6f7a1413bb3db9c95f7c2d3239f7cc5d704f194a5b224973f42c84a20576ef6238ace6c74f53f9126e340a70b6cd484c6b510dcfd18875fa66e8a1c70da564788a5172b2b8dcf51333a3f2c85d9c3f029046b094ffb7d35c4a03d1a16beaa9ed2783742f8aa851ca0c5c649273aa381dd90c95228cbfbd9fb45b0eedf64c69c469a242904f95404afde30a0d03c4b18a016f5bb74ab691064aa3ed89cc95050b222346ad0c7056";
        byte[] data = ByteUtils.hex2Bytes(hex);
        System.out.println(new String(data, StandardCharsets.US_ASCII));
        BencodingParser.BEncodeElement decode = BencodingParser.decode(data);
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

        System.out.println(ByteUtils.bytes2HexString(bytes));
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
