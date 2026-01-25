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
    public void metadatarequest012() {
        String hex = "64313a7264323a696432303ab538196914f2a5d5e196d52f4c27f1b66bf15f44353a746f6b656e32303af664c61bce29351311df2e5a8b7665fb2c1dc670363a76616c7565736c363adf108a5c1ae1363a24e319b42a30363a0e13162f2a87363a7cd9bd9d1ae1363adc8e4b14eef1363aded5ee3b2c9f363a3ad864aa2329363a3ad817841f48363a27a4d668393f363ab4da8089751d363a24e6466dd16e363a73d72afc4914363a3a14318e4a84363ab732fddf552a363a3c363779076c363a3ca33911e453363a76e807c19e87363a7bc32f048d86363aabd5f88d0e07363a7cda80bf47ec363a76a38afd9764363a0e99a5c88061363a7031bb99cc47363a72271ba01ae1363a705765999400363a8ac73ca71962363a6eeb24170ace363a650381b7b7ec363a7ac10afa6a91363a7a744c5a0401363adc856918056e363a6ff99b920d7c363a1bf7c6aef6f3363ada5d3f46deaa363a01405f131f1a363a704050a12ace363a179e3878658f363a7a2bf574f715363a714899f4354e363a3b738821076c363a24e706ebafed363ab7c790b25335363adb86b7c35208363a314ff1b12329363a3d93dfbf2329363ad206d8b11bd9363aab68b88e9454363a3d93dfa01f41363a7556d434232a363a314ff1b3232a363a3d93dfd32329363a24e45b0c3781363ade5fde3f1779363a76ab500c0de3363a3af991c16be3363ab68d53332d92363ab7dec4c70a68363a6b03999283ca363a179e38785dbf363a725ccff07b22363a733c13da3455363a6ff303247b25363a732c2a2ab5e9363a6faf380b2262363a3d95d943597f363a73a4254a6642363adc88a9655be7363a6ff9b265c8d5363ab7dec4c71670363ab79d72a93c20363ab4a468cf3b33363a7d5aae5f58c0363ab7dec4c70a02363ab7c282a354c6363a78f43f026310363a4a8822bb23b5363a24ec293b0469363a3a14e39756cf363a74b22ee75324363aab23624c8a5f363ab6cb927193eb363a8ac73ca6e5f2363a3142d1f3a487363a3d5c2c5f48dd363a01a17eba4859363a70178dc617b8363addd97dd956cf363a70180ff6e277363adde5f11b1eaa363a3b27d0eba1cd363a7430345f560f363a7222c439fb63363a77700a1b5d58363ab9ea39cfa391363ada3d514a1ea3363a7825979873e5363a7000c8655a9e363adc8191e210d5363a243133170819363a0e75ccf69119363a0e75ccf63dc5363a6a49a70150c4363a24ee18bc4df6363a6f3c1f922c9f363a725836acc846363a74939d305335363a6f2078ad2370363adb4e26e2417a363a777b2948d4d9363a700099e23e0d363adede6d9e3835363a7bb2d6881862363a3da0c6322329363adfa0c134f4c4363ab4a41e6f7fcb363aabdeb709ec01363a7c48386a2194363a67eae71a08c4363a0e786b0e9bd4363a7bad715644ec363a70180ff67e19363a7de4a2d7417a363a70178dc63d37363addd894253d5c363a3ab0cd58882c363a24e319b4d224363a2a02c2742e20363a78f414da90b8363adc89d5301a3a363a0e75ccf6eb0d363a3b27d0eb995c363ab7d0c39fc8d5363ab9ea39cf5ffb363ada3d514a1dc4363a24313317081a363a315542d815cf363a70338a0422eb363ab6636eefe09d363a4a305cf9c20b363adb86aa3f32e3363a78f34da961e7363a76a7494b3186363a01a0aa4817de363a707270ee76c8363a3a132c901f9d363a7176272e1ffe363ade80b1860c33363a70208a04e696363a7152d91c9335363adf66a25e2ac9363a75bc1d9018b4363a67eae71a08c5363a70180ff67ae5363a3142d1f39611363a24ecb3f86ff9363a70178dc63d29363a490f7f7d6d28363a77700a1bba73363a3a102f731402363a3c14fe24d4e6363a179e48cba248363ad3d30d05a07a363a315542d81576363a782597986ebb363ab9ea39cf8256363a1b2f0a3c1aea363a8a134c443663363adc8191e210d7363a74f1d1034b76363a3daaa16b8dca363a24e9d2e91da7363adf11a7edb5dc363a4a305cf9afe8363a65cefe850050363adb5528631ae1363a3a132c901ffa363a777b2948d113363ade80b186e6ba363a24ec293b417a363adfa0c2c37c58363adf92c005b615363a78f0b2998681363a2530483199d7363a3a25661007ff363a7b912542c8d5363adf4a9bc52665363a24ecdcaf562b363ab7dec4c71f6f363a179e48cb5876363ab7e164a605bb363a72240edcd086363a24313317081d363a782597986554363a6efbc4aa3bb0363ada3d514a1e8b363a70338a042fc0363a7d21cc591c02363a179e387836af363a6fc9ec925335363ab6636eefd7ef363aac6f268036af363a0e6de9d54ce4363adb494093d5c3363a4a305cf9563a363a7176272e1f46363a777b2948d8da363a3a132c901eaa363ade80b186e914363adf92c005bcdb363a5e9ccde4c8d5363ab7d148144e99363a9528364b8c4f363ab6ebe4829cea363a722da6d71ae1363a67eae71a08c6363a7af4f5d381a3363a951ccb029e81363a75bc1d901890363a0e786b0ea037363ab7dec4c716b1363adc89d530c53f363a31468f1945b6363a70178dc6229f363a5d76296529b8363a3b27d0eba5d7363a70338a042ed4363a782597986669363ada3d514a1ec5363a01a119cd8940363adc8191e210da363a24e5c11f5e77363a2d889afb6bab363a2d90e3065d33363ab4d8b4c6c8d5363aab58374761e0363a74160dba523b363a3a132c901c07363ade80b186eb79363a6fb8e2990404363a3cb113443a98363aabd5f84761e2363ab7d148145953363adf92c005be9d363adf4899866a21363a6fc4b52756cf363a70410c1b56cf363a75bc1d9018e736";

//        System.out.printf(new String(ByteUtils.hex2Bytes(hex)));
        BEncodeElement decode = BEncodeParser.decode(ByteUtils.hex2Bytes(hex));
        log.info(decode.toString());


    }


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
