package com.torrent4j.enums;

/**
 * Piece优先级，越大越高
 */
public enum PiecePriority {
    /**
     * 忽略,不下载
     */
    IGNORE(0),

    ONE(1),

    TWO(2),

    THREE(3),

    FOUR(4),
    FIVE(5),
    SIX(6),
    SEVEN(7);

    public final int value;

    PiecePriority(int value) {
        this.value = value;
    }

}
