package metadata;

import com.torrent4j.model.MetadataInfo;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

@Slf4j
public class MetadataTests {

    @Test
    public void singleFileTest() {
        MetadataInfo metadataInfo = new MetadataInfo("D://testDownload.torrent");

        log.info("name: {}", metadataInfo.getName());
    }

    @Test
    public void multiFileTest() {
        MetadataInfo metadataInfo = new MetadataInfo("D://testMulti.torrent");
        log.info("name: {}", metadataInfo.getName());
    }
}
