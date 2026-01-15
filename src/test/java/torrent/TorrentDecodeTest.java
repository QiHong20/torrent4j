package torrent;

import com.torrent4j.model.MetadataInfo;
import com.torrent4j.utils.FileUtils;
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

    @Test
    public void decode2() {
        MetadataInfo metadataInfo = new MetadataInfo(FileUtils.readAllBytes(new File("D://testTorrent.torrent").toPath()));
        log.info("infohash:{}", metadataInfo.getInfoHashHex());
        log.info("{}", metadataInfo);
    }

}
