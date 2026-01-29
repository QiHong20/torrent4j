package com.torrent4j.model;

import lombok.Data;

@Data
public class VerifyUnit {
    private byte[] data;
    /**
     * -1则表示没有了
     */
    private Integer pieceIndex;


    public VerifyUnit(byte[] data, Integer pieceIndex) {
        this.data = data;
        this.pieceIndex = pieceIndex;
    }


    public VerifyUnit() {
    }
}
