package torrent;

import com.torrent4j.model.MetadataInfo;
import com.torrent4j.utils.ByteUtils;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;

@Slf4j
public class TorrentDecodeTest {

    @Test
    public void decode() {
        MetadataInfo metadataInfo = new MetadataInfo(new File("D://ubuntu-19.10-desktop-amd64.torrent"));

        log.info("{}", metadataInfo);
    }

    public static void main(String[] args) {
        log.info(new String(ByteUtils.hex2Bytes("e2467cbf021192c241367b892230dc1e05c0580e"), StandardCharsets.US_ASCII));
    }
}
