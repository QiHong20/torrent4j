import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utp.model.UtpPacket;
import org.junit.jupiter.api.Test;

public class UtpPacketTests {

    @Test
    public void decodeSyn() {
        String hex = "41004735e3057d860000000000000000f8260000";

        byte[] bytes = ByteUtils.hex2Bytes(hex);

        UtpPacket packet = UtpPacket.decode(bytes);

        System.out.println(packet);

    }

    @Test
    public void decodeState() {
        String hex = "2100473547321358642c95a00010000005cef826";

        byte[] bytes = ByteUtils.hex2Bytes(hex);

        UtpPacket packet = UtpPacket.decode(bytes);

        System.out.println(packet);

    }

    @Test
    public void decodeData() {
        String hex = "01004736e30628899bd4143500100000f82705cd13426974546f7272656e742070726f746f636f6c00000000001800054e1fbae7a4425b6b0a3abc7fc42663368c9c52322d7142353130302d4b42456e3961213436476958";

        byte[] bytes = ByteUtils.hex2Bytes(hex);

        UtpPacket packet = UtpPacket.decode(bytes);

        System.out.println(packet);

    }

    @Test
    public void decodeState2() {
        String hex = "210047354732b8bb642c902d0010000005cef827";

        byte[] bytes = ByteUtils.hex2Bytes(hex);

        UtpPacket packet = UtpPacket.decode(bytes);

        System.out.println(packet);

    }

    @Test
    public void decodeData2() {
        String hex = "010047354732b91f642c902d0010000005cef82713426974546f7272656e742070726f746f636f6c00000000001800054e1fbae7a4425b6b0a3abc7fc42663368c9c52322d7142343632302d324d5829334f4c3977296731000000bd14006431323a636f6d706c6574655f61676f69333465313a6d6431313a6c745f646f6e746861766569376531303a73686172655f6d6f646569386531313a75706c6f61645f6f6e6c7969336531323a75745f686f6c6570756e636869346531313a75745f6d65746164617461693265363a75745f7065786931656531333a6d657461646174615f73697a6569323631353065343a72657171693530306531313a75706c6f61645f6f6e6c79693165363a796f75726970343a3ca323b565000000010e00000003093be2";

        byte[] bytes = ByteUtils.hex2Bytes(hex);

        UtpPacket packet = UtpPacket.decode(bytes);

        System.out.println(packet);

    }

    public static void main(String[] args) {
        String hex = "21004735474154bf642c90f30010000005cff829";

        byte[] bytes = ByteUtils.hex2Bytes(hex);

        UtpPacket packet = UtpPacket.decode(bytes);

        System.out.println(packet);
    }
}
