package metadata;

import com.torrent4j.model.MetadataInfo;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.bencode.DirectEncodeBytesElement;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

@Slf4j
public class MetadataTests {

    @Test
    public void singleFileTest() {
        MetadataInfo metadataInfo = new MetadataInfo("D://111.torrent");

        log.info("name: {}", metadataInfo.getName());


    }

    @Test
    public void toTorrentFile() throws IOException {
        MetadataInfo metadataInfo = new MetadataInfo("D://111.torrent");
        log.info("name: {}", metadataInfo.getName());

        Map<String, Object> map = new HashMap<>();
        map.put("info", new DirectEncodeBytesElement(metadataInfo.getMetadataBytes()));
        Files.write(new File("D://222.torrent").toPath(), BEncodeParser.encode(map));
    }

    @Test
    public void multiFileTest() {
        MetadataInfo metadataInfo = new MetadataInfo("D://testMulti.torrent");
        log.info("name: {}", metadataInfo.getName());
    }
}
