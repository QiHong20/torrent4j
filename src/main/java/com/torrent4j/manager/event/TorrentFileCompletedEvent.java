package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import com.torrent4j.model.TorrentFile;
import lombok.Getter;

/**
 * 任务某个文件完成事件
 */
public class TorrentFileCompletedEvent extends TorrentEvent {

    @Getter
    private final int fileIndex;

    @Getter
    private final String fileName;


    public TorrentFileCompletedEvent(Task task, TorrentFile torrentFile) {
        super(task);
        this.fileIndex = torrentFile.getIndex();
        this.fileName = torrentFile.getFullPath();

    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.FILE_COMPLETED;
    }


}
