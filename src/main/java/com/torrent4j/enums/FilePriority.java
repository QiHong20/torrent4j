package com.torrent4j.enums;

/**
 * 文件优先级，越大越高
 */
public enum FilePriority {
    /**
     * 忽略,不下载
     */
    IGNORE(0),

    ONE(1),
    /**
     * default
     */
    TWO(2),

    THREE(3),

    FOUR(4);


    public final int value;

    FilePriority(int value) {
        this.value = value;
    }

    public PiecePriority getPiecePriority() {
        switch ( this) {
            case IGNORE -> {
                return PiecePriority.IGNORE;
            }
            case ONE -> {
                return PiecePriority.ONE;
            }
            case TWO -> {
                return PiecePriority.THREE;
            }
            case THREE -> {
                return PiecePriority.FIVE;
            }

            case FOUR -> {
                return PiecePriority.SEVEN;
            }
            default -> {
                return PiecePriority.ONE;
            }
        }

    }
}
