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
//        String hex = "64313a7264323a696432303acde31f1c31b8d3776b2af1932d424d303030312d353a746f6b656e33323a3133366133336432633636316465623536383433316136323564366534303432363a76616c7565736c363ab6cb63495208363a7af0e38d2b7c363a7556d4321f42363a314ff18b1f42363a3d93dacc1f41363a74f842104ae9363a7001c0401a0a363ada5d3fe21f41363a770eb818c8d5363a314ff1921f41363addd54c2a56cf363a2759e507567b363a7c49cc0168f6363a73ecb14956cf363a314ff19b1f42363aab68b94c9402363a3da0c6342329363aa3ccea7356cf363a0ed4d25556cf363ada5d3fe92329363a7556d419232a363a3ad817a91f41363a3d93df8b1f42363a75b3f93f340b363a750e8d3356cf363adebb0db16702363a751ab9ad56cf363a79e243b256cf363a77859cf94454363a6f01d67f34bb363a3ad83f431f41363a78ef4e8a5a47363aaf2a2491ef37363ab739c48c85b9363a7031a9aa2445363a8c4bb82e56cf363ab7d013a01e0e363ab7f1376fbc40363a3ad83f5f1f41363a706fd0fe5feb363a1b27cea656cf363a6518c7af32d9363a85ce20a0cb36363a78e69568181d363a314ff1b61f42363ada5d3fe52329363a782433624e00363adcc82785bc6e363a314ff185232a363a707293b160fc363a741541ea56cf363a6554ac4849cd363a714d014328f9363a0e99217d1d7a363a3ad817ba232a363a67fcca7b661c363a3da622952747363a7b58fd0711f3363a1b2f0ad16379363a314ff1932329363a7556d430232a363ada45828656cf363a3da0eb052331363a3da0d23d2329363a3ad864832329363a1b1194bfca8c363a72e1ef845cc5363ada11448f2400363adeb9e5471f41363a3d93dfb41f42363a3d93df6c1f42363ab7a7d9d21dbc363a314ff190232a363a314ff18d1f41363a7556d4351f41363adf6f680ddac2363ad25b26633e74363a27ac1a2b5525363a751960990402363a314ff18f1f41363a3149ed0368c5363adfc7106e541f363a3ad864c31f41363a314ff1871f41363a7baecc8356cd363a3d8d491e3bed363a3a3f89d9ffff363ab784b9ad6276363a7ac3113056cf363a3ad864a41f41363ab65b5219532f363a3d93df681f42363a3d93dfeb1f41363a3ad83f65232a363a7141188756cf363a3d93dfa31f42363a6fc901034c48363a0e09060051dc363a3da0d238232a363a7061c9df23ce363a3d93dfa42329363a702ff01c63ef363adeb9e5491f42363a7788801e0e28363ab4a452732057363a314ff1b1232a363a3b29f64236ba363a0edcb5091d7a363aabd94b8f5bef363a6a498640606f363a3d93df52232a363a0e9a47c36039363a3ad864b6232a363a1b27ce3956cf363a3da0d2372329363a7556d43c2329363a78e0f54b50de363a72e127eb3ad8363a3d93dfe81f41363adb89945dffff363a7d24714956cf363a702725bf161a363a7c902b6fc589363a725869c433d8363a78e5a8494ca2363adcbfa33656cf363adb896d68ffff363aadb542e41ca0363a703161aa5d98363a3d93dfd01f41363a9d9ce27dd431363a65e40b001d2e363ab75e442d5891363a7001d8e8551e363a3cbf3d2456cf363a3d93df841f42363ada5d3fda2329363a3d93dacb2329363ab4a44262573e363a2a66270ca3be363ab7e22ff656cf363a27bc619166a5363a7556d457232a363a3d93dac6232a363a3d93df5f232a363a3ad8649e2329363a6f47d48e4046363a6f1d608c1770363a314ff1912329363a3d93dff31f41363a314ff1ef1f42363aab2ae35223a4363a3ad864ae2329363a714d03ae147a363ada12ccc79d0a363a3d93dfdc232a363a716dcfd793fe363a7787a1a156cf363adcbfa33b56cf363a314ff19a1f41363aafa579750400363a3d8db53db593363a314ff1951f42363a3d93dfb22329363a1bba8c761fbc363a7255e82749cd363adef5c3a52020363adeb9e54a2329363a3d93dffb232a363a0edf5840dd40363a6a92d4cb5400363a0edd25f342c9363ad2f4612a56cf363a24213caf3038363a314ff1891f41363a7b74db8f398a363a7b7976ff38f1363a7556d4751f41363a3ad817a32336363a3d93df731f42363adcc82b7056cf363a71f8fd3256cf363a314ff18a232a363ada5d3fc11f42363a7c7eb7fa4927363a7c4f70fd56aa363a750e8d7156cf363adf6f6824dac1363a314ff18c1f42363a3d93dfc72329363adf654487533e363a7c4f1c7b56aa363adeb9e54d1f42363ab4a45c771a0a363a72e1f3c23ad8363a24ee8a8c243a363a27b8515e61a9363ada5d3f3cdea9363a79e607fa5fae363a76969c754e22363a3ad83f6f2329363a3d93dfc1232a363a6a6ff7f256cf363a7787a13856cf363a3d93df621f42363a314ff194232a363a3d93df852329363a73ecb70256cf363a3d93dff9232a363a72666fc45acf363adac9fe1556cf363a3ad817b41f42363a314ff1842329363aab68b84d0e1b363a3ad817f31f49363a7556d4211f41363ab65b0511532f363a1b2f08956379363adeb9e554232a363a3da0eb0c232e363a0e13b0325e7e363a73ee626956cf363ab781aa9a56cf363a3c89243e4d7d363a3d93dad32329363a314ff196232a363aa1b286ee465d363a7412594a42c9363aabd5bf8a645c363a777818ea56cf363a714ab9db56cf363a6f01d70634bb363adef5faa12020363ada5d3fd32329363a73e713a356cf363a1bba8a641fbc363a3d93df441f41363a314ff1861f42363a3da0c1d3232a363a6e52123e56cf363a72666da13323363addeaed28547a363a3de0a7b83dab363a3d93dfda232a363a702037091a0a363ada5bed";
        String hex = "64313a7264323a696432303acde31f1c31b8d3776b2af1932d424d303030312d353a746f6b656e33323a3133366133336432633636316465623536383433316136323564366534303432363a76616c7565736c363ab6cb63495208363a7af0e38d2b7c363a7556d4321f42363a314ff18b1f42363a3d93dacc1f41363a74f842104ae9363a7001c0401a0a363ada5d3fe21f41363a770eb818c8d5363a314ff1921f41363addd54c2a56cf363a2759e507567b363a7c49cc0168f6363a73ecb14956cf363a314ff19b1f42363aab68b94c9402363a3da0c6342329363aa3ccea7356cf363a0ed4d25556cf363ada5d3fe92329363a7556d419232a363a3ad817a91f41363a3d93df8b1f42363a75b3f93f340b363a750e8d3356cf363adebb0db16702363a751ab9ad56cf363a79e243b256cf363a77859cf94454363a6f01d67f34bb363a3ad83f431f41363a78ef4e8a5a47363aaf2a2491ef37363ab739c48c85b9363a7031a9aa2445363a8c4bb82e56cf363ab7d013a01e0e363ab7f1376fbc40363a3ad83f5f1f41363a706fd0fe5feb363a1b27cea656cf363a6518c7af32d9363a85ce20a0cb36363a78e69568181d363a314ff1b61f42363ada5d3fe52329363a782433624e00363adcc82785bc6e363a314ff185232a363a707293b160fc363a741541ea56cf363a6554ac4849cd363a714d014328f9363a0e99217d1d7a363a3ad817ba232a363a67fcca7b661c363a3da622952747363a7b58fd0711f3363a1b2f0ad16379363a314ff1932329363a7556d430232a363ada45828656cf363a3da0eb052331363a3da0d23d2329363a3ad864832329363a1b1194bfca8c363a72e1ef845cc5363ada11448f2400363adeb9e5471f41363a3d93dfb41f42363a3d93df6c1f42363ab7a7d9d21dbc363a314ff190232a363a314ff18d1f41363a7556d4351f41363adf6f680ddac2363ad25b26633e74363a27ac1a2b5525363a751960990402363a314ff18f1f41363a3149ed0368c5363adfc7106e541f363a3ad864c31f41363a314ff1871f41363a7baecc8356cd363a3d8d491e3bed363a3a3f89d9ffff363ab784b9ad6276363a7ac3113056cf363a3ad864a41f41363ab65b5219532f363a3d93df681f42363a3d93dfeb1f41363a3ad83f65232a363a7141188756cf363a3d93dfa31f42363a6fc901034c48363a0e09060051dc363a3da0d238232a363a7061c9df23ce363a3d93dfa42329363a702ff01c63ef363adeb9e5491f42363a7788801e0e28363ab4a452732057363a314ff1b1232a363a3b29f64236ba363a0edcb5091d7a363aabd94b8f5bef363a6a498640606f363a3d93df52232a363a0e9a47c36039363a3ad864b6232a363a1b27ce3956cf363a3da0d2372329363a7556d43c2329363a78e0f54b50de363a72e127eb3ad8363a3d93dfe81f41363adb89945dffff363a7d24714956cf363a702725bf161a363a7c902b6fc589363a725869c433d8363a78e5a8494ca2363adcbfa33656cf363adb896d68ffff363aadb542e41ca0363a703161aa5d98363a3d93dfd01f41363a9d9ce27dd431363a65e40b001d2e363ab75e442d5891363a7001d8e8551e363a3cbf3d2456cf363a3d93df841f42363ada5d3fda2329363a3d93dacb2329363ab4a44262573e363a2a66270ca3be363ab7e22ff656cf363a27bc619166a5363a7556d457232a363a3d93dac6232a363a3d93df5f232a363a3ad8649e2329363a6f47d48e4046363a6f1d608c1770363a314ff1912329363a3d93dff31f41363a314ff1ef1f42363aab2ae35223a4363a3ad864ae2329363a714d03ae147a363ada12ccc79d0a363a3d93dfdc232a363a716dcfd793fe363a7787a1a156cf363adcbfa33b56cf363a314ff19a1f41363aafa579750400363a3d8db53db593363a314ff1951f42363a3d93dfb22329363a1bba8c761fbc363a7255e82749cd363adef5c3a52020363adeb9e54a2329363a3d93dffb232a363a0edf5840dd40363a6a92d4cb5400363a0edd25f342c9363ad2f4612a56cf363a24213caf3038363a314ff1891f41363a7b74db8f398a363a7b7976ff38f1363a7556d4751f41363a3ad817a32336363a3d93df731f42363adcc82b7056cf363a71f8fd3256cf363a314ff18a232a363ada5d3fc11f42363a7c7eb7fa4927363a7c4f70fd56aa363a750e8d7156cf363adf6f6824dac1363a314ff18c1f42363a3d93dfc72329363adf654487533e363a7c4f1c7b56aa363adeb9e54d1f42363ab4a45c771a0a363a72e1f3c23ad8363a24ee8a8c243a363a27b8515e61a9363ada5d3f3cdea9363a79e607fa5fae363a76969c754e22363a3ad83f6f2329363a3d93dfc1232a363a6a6ff7f256cf363a7787a13856cf363a3d93df621f42363a314ff194232a363a3d93df852329363a73ecb70256cf363a3d93dff9232a363a72666fc45acf363adac9fe1556cf363a3ad817b41f42363a314ff1842329363aab68b84d0e1b363a3ad817f31f49363a7556d4211f41363ab65b0511532f363a1b2f08956379363adeb9e554232a363a3da0eb0c232e363a0e13b0325e7e363a73ee626956cf363ab781aa9a56cf363a3c89243e4d7d363a3d93dad32329363a314ff196232a363aa1b286ee465d363a7412594a42c9363aabd5bf8a645c363a777818ea56cf363a714ab9db56cf363a6f01d70634bb363adef5faa12020363ada5d3fd32329363a73e713a356cf363a1bba8a641fbc363a3d93df441f41363a314ff1861f42363a3da0c1d3232a363a6e52123e56cf363a72666da13323363addeaed28547a363a3de0a7b83dab363a3d93dfda232a363a702037091a0a363ada5bed";

        log.info(new String(ByteUtils.hex2Bytes(hex), StandardCharsets.US_ASCII));
        BEncodeElement decode = BEncodeParser.decode(ByteUtils.hex2Bytes(hex));
        log.info(decode.toString());
        if (decode instanceof DictBEncodeElement dictBEncodeElement) {


            DictBEncodeElement r = dictBEncodeElement.getDict("r");
            log.info(r.toString());

        }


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
