package com.torrent4j.manager;

import com.torrent4j.dht.DHT;

public class TaskManager {

    /**
     * DHT实例
     */
    DHT dht = new DHT(5000);

    public TaskManager() {
        dht.start();
    }

}
