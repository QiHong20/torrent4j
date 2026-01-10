package metadata;

import com.torrent4j.model.MetadataInfo;
import com.torrent4j.utils.TorrentUtils;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;

@Slf4j
public class CheckFileTests {
    /**
     * 从一个peer,通过torrentFile下载全部（metadataInfo 、file piece
     */
    @Test
    public void verifyFile() throws InterruptedException {
        MetadataInfo metadataInfo = MetadataInfo.getMetadataInfo(new File("D://testTorrent.torrent"));
        TorrentUtils.FileVerifyResult result = TorrentUtils.verifyFile(new File("D://testDownloadtestIgnore"), metadataInfo);

        log.info("{}", result);

    }

}
