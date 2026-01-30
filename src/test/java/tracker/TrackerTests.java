package tracker;

import com.google.common.collect.Lists;
import com.torrent4j.manager.TaskManager;
import com.torrent4j.manager.TrackerManager;
import com.torrent4j.model.TaskManagerConfig;
import com.torrent4j.model.TorrentHandle;
import com.torrent4j.model.Tracker;
import com.torrent4j.utils.ByteUtils;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.io.File;

@Slf4j
public class TrackerTests {
    @Test
    public void httpScaper() throws InterruptedException {
        TaskManager taskManager = new TaskManager(6881, TaskManagerConfig.defaultConfig().setEnableDht(false));
        taskManager.addTracker("https://tr.nyacat.pw:443/announce");

        TrackerManager trackerManager = taskManager.getTrackerManager();

        trackerManager.scaper(Lists.newArrayList(ByteUtils.hex2Bytes("e2467cbf021192c241367b892230dc1e05c0580e")));

        Thread.sleep(100000);

    }

    @Test
    public void httpAnnounce() throws InterruptedException {
        TaskManager taskManager = new TaskManager(6881, TaskManagerConfig.defaultConfig().setEnableDht(false));
        taskManager.addTracker("https://tr.nyacat.pw:443/announce");

        taskManager.getTaskManagerConfig().setEnableTracker(false);

        TorrentHandle download = taskManager.download("magnet:?xt=urn:btih:e2467cbf021192c241367b892230dc1e05c0580e&dn=ubuntu-19.10-desktop-amd64.iso&tr=https%3A%2F%2Ftorrent.ubuntu.com%2Fannounce&tr=https%3A%2F%2Fipv6.torrent.ubuntu.com%2Fannounce", new File("D://torrent4j"));


        TrackerManager trackerManager = taskManager.getTrackerManager();

        trackerManager.announce(download.getTask());

        Thread.sleep(100000);

    }

    @Test
    public void udpConnect() throws InterruptedException {
        TaskManager taskManager = new TaskManager(6881, TaskManagerConfig.defaultConfig().setEnableDht(false));
        taskManager.getTaskManagerConfig().getLogConfig().setEnableTracker(true);
        Tracker tracker = taskManager.addTracker("udp://tracker.opentrackr.org:1337/announce");
        TrackerManager trackerManager = taskManager.getTrackerManager();
        trackerManager.connect(tracker);
        Thread.sleep(100000000);

    }

    @Test
    public void udpScaper() throws InterruptedException {
        TaskManager taskManager = new TaskManager(6881, TaskManagerConfig.defaultConfig().setEnableDht(false));
        taskManager.getTaskManagerConfig().getLogConfig().setEnableTracker(true);
//        Tracker tracker = taskManager.addTracker("udp://tracker.opentrackr.org:1337/announce");
        Tracker tracker = taskManager.addTracker("udp://open.stealth.si:80/announce");
//        Tracker tracker = taskManager.addTracker("udp://tracker.torrent.eu.org:451/announce");
//        Tracker tracker = taskManager.addTracker("udp://tracker.0x7c0.com:6969/announce");
//        Tracker tracker = taskManager.addTracker("udp://tracker3.t-1.org:6969/announce");
//        Tracker tracker = taskManager.addTracker("udp://tracker.ducks.party:1984/announce");
        TrackerManager trackerManager = taskManager.getTrackerManager();
        trackerManager.connect(tracker);

        tracker.waitConnected();

        trackerManager.scaper(Lists.newArrayList(ByteUtils.hex2Bytes("e2467cbf021192c241367b892230dc1e05c0580e")));

        Thread.sleep(100000);

    }

    @Test
    public void udpAnnounce() throws InterruptedException {
        TaskManager taskManager = new TaskManager(6881, TaskManagerConfig.defaultConfig().setEnableDht(false));
        taskManager.getTaskManagerConfig().getLogConfig().setEnableTracker(true);

        TorrentHandle download = taskManager.download("magnet:?xt=urn:btih:e2467cbf021192c241367b892230dc1e05c0580e&dn=ubuntu-19.10-desktop-amd64.iso&tr=https%3A%2F%2Ftorrent.ubuntu.com%2Fannounce&tr=https%3A%2F%2Fipv6.torrent.ubuntu.com%2Fannounce", new File("D://torrent4j"));


        TrackerManager trackerManager = taskManager.getTrackerManager();
//        Tracker tracker = taskManager.addTracker("udp://tracker.opentrackr.org:1337/announce");
        Tracker tracker = taskManager.addTracker("udp://open.stealth.si:80/announce");
//        Tracker tracker = taskManager.addTracker("udp://tracker.torrent.eu.org:451/announce");
//        Tracker tracker = taskManager.addTracker("udp://tracker.0x7c0.com:6969/announce");
//        Tracker tracker = taskManager.addTracker("udp://tracker3.t-1.org:6969/announce");
//        Tracker tracker = taskManager.addTracker("udp://tracker.ducks.party:1984/announce");
        trackerManager.connect(tracker);

        tracker.waitConnected();
        trackerManager.announce(download.getTask());

        Thread.sleep(100000);

    }
}
