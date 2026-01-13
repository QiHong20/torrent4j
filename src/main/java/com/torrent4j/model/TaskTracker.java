package com.torrent4j.model;

import com.torrent4j.manager.Task;
import lombok.Getter;
import lombok.Setter;

/**
 * 任务tracker关联关系
 */
public class TaskTracker {

    @Getter
    private final Tracker tracker;
    private final Task task;


    /**
     * 连接间隔（秒）
     */
    @Getter
    @Setter
    private Integer interval;
    /**
     * 最小连接间隔（秒）
     */
    @Getter
    @Setter
    private Integer minInterval;

    /**
     * 上一次发送的时间
     */
    @Getter
    @Setter
    private long lastSendTime;
    @Getter
    @Setter
    private long lastReceiveTime;

    @Getter
    @Setter
    private Integer complete;

    @Getter
    @Setter
    private Integer incomplete;


    /**
     * 失败原因
     */
    private String failureReason;

    public TaskTracker(Tracker tracker, Task task) {
        this.tracker = tracker;
        this.task = task;
    }
}
