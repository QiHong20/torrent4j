package generateTorrent;


import com.torrent4j.model.MetadataInfo;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.TorrentUtils;
import com.torrent4j.utils.bencode.BEncodeElement;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

@Slf4j
public class GenerateTorrentFileTests {

    @Test
    public void generateTorrentFile() throws IOException {
        TorrentUtils.GenerateTorrent metadataInfo = TorrentUtils.createMetadataInfo(new File("D://jdk-21_linux-x64_bin.tar.gz"));

        log.info("{}", metadataInfo);
        Files.write(new File("D://testTorrent2.torrent").toPath(), metadataInfo.toBytes());
    }

    @Test
    public void createMetadataInfoByDirectory() throws IOException {
        TorrentUtils.GenerateTorrent metadataInfo = TorrentUtils.createMetadataInfo(new File("D://torrent4j//seed//testTorrent"));

        log.info("{}", metadataInfo);
        File file = new File("D://testTorrent3.torrent");
        byte[] bytes = metadataInfo.toBytes();
        Files.write(file.toPath(), bytes);

        BEncodeElement decode = BEncodeParser.decode(bytes);


        MetadataInfo metadataInfo1 = new MetadataInfo(file);
        log.info("{}", metadataInfo1);
    }
}
