package com.torrent4j.manager;

import com.torrent4j.enums.TrackerConnectionMode;
import com.torrent4j.enums.TrackerState;
import com.torrent4j.model.AnnounceRequest;
import com.torrent4j.model.ScrapeRequest;
import com.torrent4j.model.Tracker;
import com.torrent4j.model.TrackerHandler;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import com.torrent4j.utils.bencode.StringBEncodeElement;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
public class TrackerManager {

    /**
     * 任务管理器
     */
    private final TaskManager taskManager;

    /**
     * address => tracker
     */
    private final Map<String, Tracker> trackerMap = new ConcurrentHashMap<>();

    private final TrackerHandler trackerHandler = new TrackerHandler(this);

    public TrackerManager(TaskManager taskManager) {
        this.taskManager = taskManager;
    }

    /**
     * 抓取
     */
    public void scaper(List<byte[]> infoHashList) {
        trackerMap.values()
                .stream()
                .filter(v -> v.getState() != TrackerState.CANNOT_CONNECT)
                .forEach(tracker -> {
                    if (tracker.getConnectionMode() == TrackerConnectionMode.Http) {
                        trackerHandler.scrape(new ScrapeRequest(tracker, infoHashList));
                    } else {
                        throw new RuntimeException("暂未实现");
                    }
                });
    }

    public void announce(Task task) {

        trackerMap.values()
                .stream()
                .filter(v -> v.getState() != TrackerState.CANNOT_CONNECT)
                .forEach(tracker -> {
                    if (tracker.getConnectionMode() == TrackerConnectionMode.Http) {
                        AnnounceRequest announceRequest = new AnnounceRequest(tracker, task);
                        trackerHandler.announce(announceRequest);
                    } else {
                        throw new RuntimeException("暂未实现");
                    }
                });
    }


    public void onAnnounce(Tracker tracker, byte[] infoHash, byte[] data) {

    }

    public void addTracker(String address) {
        if (trackerMap.containsKey(address)) {
            return;
        }
        trackerMap.put(address, new Tracker(address));
    }

    public void onScrape(ScrapeRequest scrapeRequest, byte[] body) {
        log.debug("Scrape: ", scrapeRequest);

        BEncodeElement decode = BEncodeParser.decode(body);

        if (decode instanceof DictBEncodeElement dict) {
            BEncodeElement bEncodeElement = dict.get("files");
            if (bEncodeElement instanceof DictBEncodeElement files) {
                Set<StringBEncodeElement> keySet = files.keySet();

                for (StringBEncodeElement stringBEncodeElement : keySet) {
                    byte[] infoHash = stringBEncodeElement.getStringBytes();
                    BEncodeElement fileElement = files.get(stringBEncodeElement);
                    if (fileElement instanceof DictBEncodeElement fileDict) {

                        String name = BEncodeParser.getString(fileDict, "name", StandardCharsets.UTF_8);
                        //正在下载的节点数量
                        Integer incomplete = BEncodeParser.getInt(fileDict, "incomplete");
                        //下载次数(完成次数，跟踪器记录的完成次数总数（“event=complete”，即客户端完成了种子文件的下载）
                        Integer downloaded = BEncodeParser.getInt(fileDict, "downloaded");
                        //种子节点数量
                        Integer complete = BEncodeParser.getInt(fileDict, "complete");

                        log.debug("Scrape: infoHash:{} ,name:{},incomplete:{},downloaded:{},complete:{}", ByteUtils.bytes2HexString(infoHash), name, incomplete, downloaded, complete);
                    }


                }


            }
        }
    }
}
