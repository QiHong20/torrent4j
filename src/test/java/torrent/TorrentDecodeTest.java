package torrent;

import com.torrent4j.model.MetadataInfo;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;

@Slf4j
public class TorrentDecodeTest {

    @Test
    public void decode() {
        MetadataInfo metadataInfo = new MetadataInfo(new File("D://ubuntu-19.10-desktop-amd64.torrent"));

        log.info("{}", metadataInfo);
    }
}
