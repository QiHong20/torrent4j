package tracker;

import com.google.common.collect.Lists;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.TrackerManager;
import com.torrent4j.utils.ByteUtils;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

@Slf4j
public class ScaperTests {
    @Test
    public void httpScaper() throws InterruptedException {
        TaskManager taskManager = new TaskManager(6881, false);
        taskManager.addTracker("https://tr.nyacat.pw:443/announce");

        TrackerManager trackerManager = taskManager.getTrackerManager();

        trackerManager.scaper(Lists.newArrayList(ByteUtils.hex2Bytes("e2467cbf021192c241367b892230dc1e05c0580e")));

        Thread.sleep(100000);

    }

    @Test
    public void udpScaper() throws InterruptedException {
        TaskManager taskManager = new TaskManager(6881, false);
        taskManager.addTracker("udp://tracker.opentrackr.org:1337/announce");

        TrackerManager trackerManager = taskManager.getTrackerManager();

        trackerManager.scaper(Lists.newArrayList(ByteUtils.hex2Bytes("e2467cbf021192c241367b892230dc1e05c0580e")));

        Thread.sleep(100000);

    }
}
