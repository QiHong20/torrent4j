package com.torrent4j.manager;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.enums.PeerSource;
import com.torrent4j.enums.TrackerConnectionMode;
import com.torrent4j.enums.TrackerState;
import com.torrent4j.model.*;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import com.torrent4j.utils.NetUtils;
import com.torrent4j.utils.TorrentUtils;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import com.torrent4j.utils.bencode.StringBEncodeElement;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
public class TrackerManager {

    /**
     * 任务管理器
     */
    @Getter
    private final TaskManager taskManager;

    /**
     * address => tracker
     */
    private final Map<String, Tracker> trackerMap = new ConcurrentHashMap<>();

    private final HttpTrackerHandler httpTrackerHandler = new HttpTrackerHandler(this);
    private final UdpTrackerHandler udpTrackerHandler = new UdpTrackerHandler(this);


    /**
     * transactionId => infoHash
     * 用于在udp消息接收的时候判断是utp还是tracker
     */
    @Getter
    private final Cache<Integer, TrackerMessageCache> cache = CacheBuilder.newBuilder().maximumSize(1000).expireAfterWrite(2, TimeUnit.MINUTES).build();

    /**
     * 单线程定时器，定时通过tracker宣告task
     */
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();


    public TrackerManager(TaskManager taskManager) {
        this.taskManager = taskManager;
        scheduler.scheduleAtFixedRate(() -> {
            if (!taskManager.getTaskManagerConfig().isEnableTracker()) {
                return;
            }
            taskManager.getRunningTasks()
                    .forEach(task -> {
                        if (taskManager.printTrackerLog()) {
                            log.debug("任务 {} 正在宣告 ", task.getInfoHash());
                        }

                        trackerMap.values().stream().filter(v -> v.getState() != TrackerState.CANNOT_CONNECT)
                                .forEach(tracker -> {
                                    if (tracker.getConnectionId() == null) {
                                        connect(tracker);
                                    } else {
                                        announce(task);
                                    }
                                });
                    });
        }, 0, 10, TimeUnit.SECONDS);
    }

    public Tracker addTracker(String address) {
        if (trackerMap.containsKey(address)) {
            return null;
        }
        Tracker value = new Tracker(address);
        trackerMap.put(address, value);
        return value;
    }


    /**
     * 抓取
     */
    public void scaper(List<byte[]> infoHashList) {
        trackerMap.values()
                .stream()
                .filter(v -> v.getState() != TrackerState.CANNOT_CONNECT)
                .forEach(tracker -> {
                    TrackerScrapeRequest trackerScrapeRequest = new TrackerScrapeRequest(tracker, infoHashList);
                    if (tracker.getConnectionMode() == TrackerConnectionMode.Http) {
                        httpTrackerHandler.scrape(trackerScrapeRequest);
                    } else {
                        Integer transactionId = udpTrackerHandler.scrape(trackerScrapeRequest);
                        if (transactionId != null) {
                            cache.put(transactionId, new TrackerMessageCache(infoHashList, tracker));
                        }
                    }
                });
    }

    /**
     * 连接
     */
    public void connectAll() {
        trackerMap.values()
                .stream()
                .filter(v -> v.getState() != TrackerState.CANNOT_CONNECT)
                .forEach(tracker -> {
                    TrackerConnectRequest trackerScrapeRequest = new TrackerConnectRequest(tracker);
                    if (tracker.getConnectionMode() == TrackerConnectionMode.Udp) {
                        udpTrackerHandler.connect(trackerScrapeRequest);
                    }
                });
    }

    public void connect(Tracker tracker) {
        if (tracker.getConnectionMode() != TrackerConnectionMode.Udp) {
            return;
        }
        TrackerConnectRequest trackerScrapeRequest = new TrackerConnectRequest(tracker);
        udpTrackerHandler.connect(trackerScrapeRequest);
    }

    public void announce(Task task) {
        trackerMap.values()
                .stream()
                .filter(v -> v.getState() != TrackerState.CANNOT_CONNECT)
                .forEach(tracker -> {
                    if (!task.canAnnounce(tracker)) {
                        return;
                    }
                    AnnounceRequest announceRequest = new AnnounceRequest(tracker, task);
                    if (tracker.getConnectionMode() == TrackerConnectionMode.Http) {
                        httpTrackerHandler.announce(announceRequest);
                    } else {
                        Integer transactionId = udpTrackerHandler.announce(announceRequest);
                        if (transactionId != null) {
                            cache.put(transactionId, new TrackerMessageCache(announceRequest.getInfoHash(), tracker));
                        }
                    }
                    task.addTracker(tracker);
                });
    }

    /**
     * udp connect 消息
     */
    public void onConnect(byte[] data) {
        ByteBuf buf = Unpooled.wrappedBuffer(data);
        int action = buf.readInt();
        int transactionId = buf.readInt();

        byte[] connectionId = new byte[8];
        buf.readBytes(connectionId);

        trackerMap.values().stream().filter(v -> v.getState() == TrackerState.CONNECTING)
                .filter(v -> Objects.equals(v.getTransactionId(), transactionId))
                .forEach(v -> {
                    if (taskManager.printTrackerLog()) {
                        log.debug("tracker 连接成功: {} {}", v.getHost(), v.getPort());
                    }
                    v.onConnected(connectionId);
                });


    }

    /**
     * udp announce 消息
     */
    public void onAnnounce(byte[] data) {
        ByteBuf buf = Unpooled.wrappedBuffer(data);
        int action = buf.readInt();
        int transactionId = buf.readInt();
        int interval = buf.readInt();
        //正在下载的
        int leechers = buf.readInt();
        int seeders = buf.readInt();
        TrackerMessageCache byTransactionId = getByTransactionId(transactionId);
        Task task = taskManager.getTask(byTransactionId.getInfoHash());
        if (task == null) {
            return;
        }
        task.updateTrackerInterval(byTransactionId.getTracker(), interval, interval, seeders, leechers);
        byte[] bytes = ByteUtils.byteBuf2Bytes(buf);

        List<NetUtils.IpPort> ipPorts = TorrentUtils.parsePeers(bytes);

        for (NetUtils.IpPort ipPort : ipPorts) {
            log.debug("tracker return peer:{}:{}", ipPort.getIp(), ipPort.getPort());
        }
    }


    /**
     * http announce 消息
     */
    public void onAnnounce(Tracker tracker, byte[] infoHash, byte[] data) {
        log.debug("onAnnounce: {}", ByteUtils.bytes2HexString(data));
        // 解析响应
        BEncodeElement decode = BEncodeParser.decode(data);
        Task task = taskManager.getTask(infoHash);
        if (task == null) {
            return;
        }
        if (decode instanceof DictBEncodeElement dict) {

            Integer interval = dict.getInteger("interval");
            Integer minInterval = dict.getInteger("min interval");

            //TODO 这俩待定
            Integer complete = dict.getInteger("interval");
            Integer incomplete = dict.getInteger("incomplete");
            task.updateTrackerInterval(tracker, interval, minInterval, complete, incomplete);
            byte[] peers = dict.getBytes("peers");

            if (peers != null && peers.length > 0) {
                // 解析peers 并且尝试连接
                List<NetUtils.IpPort> ipPorts = TorrentUtils.parsePeers(peers);
                for (NetUtils.IpPort ipPort : ipPorts) {
                    task.connectToPeer(new PendingPeer(ConnectionRole.CLIENT, PeerSource.TRACKER, ipPort.getIp(), ipPort.getPort()));
                }
            }

            byte[] peers6 = dict.getBytes("peers6");
            if (peers6 != null && peers6.length > 0) {
                // 解析peers6 并且尝试连接
                List<NetUtils.IpPort> ipPorts = TorrentUtils.parsePeers6(peers6);
                for (NetUtils.IpPort ipPort : ipPorts) {
                    task.connectToPeer(new PendingPeer(ConnectionRole.CLIENT, PeerSource.TRACKER, ipPort.getIp(), ipPort.getPort()));
                }
            }


        }


    }


    /**
     * udp scrape 消息
     */
    public void onScrape(byte[] data) {
        ByteBuf buf = Unpooled.wrappedBuffer(data);
        int action = buf.readInt();
        int transactionId = buf.readInt();
        int seeders = buf.readInt();
        int completed = buf.readInt();
        int leechers = buf.readInt();

        byte[] bytes = ByteUtils.byteBuf2Bytes(buf);

        List<NetUtils.IpPort> ipPorts = TorrentUtils.parsePeers(bytes);

        for (NetUtils.IpPort ipPort : ipPorts) {
            log.debug("peer:{}:{}", ipPort.getIp(), ipPort.getPort());
        }
    }

    /**
     * http scrape 消息
     */
    public void onScrape(TrackerScrapeRequest trackerScrapeRequest, byte[] body) {
        log.debug("Scrape: {}", trackerScrapeRequest);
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

    public TrackerMessageCache getByTransactionId(int transactionId) {
        return cache.getIfPresent(transactionId);
    }

    public void shutdown() {
        //清除缓存
        cache.invalidateAll();
    }
}
