package com.torrent4j.manager;

import com.torrent4j.model.Tracker;
import com.torrent4j.model.TrackerHandler;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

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
    public void scaper() {
        //TODO
    }

    public void announce() {
        //TODO
    }


    public void onAnnounce(Tracker tracker, byte[] infoHash, byte[] data) {

    }

    public void addTracker(String address) {
        if (trackerMap.containsKey(address)) {
            return;
        }
        trackerMap.put(address, new Tracker(address));
    }
}
