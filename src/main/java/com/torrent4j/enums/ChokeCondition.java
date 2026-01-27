package com.torrent4j.enums;

/**
 * 阻塞情况
 */
public enum ChokeCondition {
    /**
     * 不阻塞
     */
    UNCHOKED(0),
    /**
     * 阻塞(对方已下载完成
     */
    CHOKED_FINISHED(1),
    /**
     * 阻塞（对方未准备好）
     */
    CHOKED_NOT_READY(2),

    /**
     * 阻塞（吸血节点）（对方进度不更新）
     */
    CHOKED_LEECH1(3),

    /**
     * 阻塞（吸血节点）（对方分享率过低）
     */
    CHOKED_LEECH2(4);


    public final int value;

    ChokeCondition(int value) {
        this.value = value;
    }

}
