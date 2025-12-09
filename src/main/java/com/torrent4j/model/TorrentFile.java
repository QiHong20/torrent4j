package com.torrent4j.model;

import com.torrent4j.manager.PieceManager;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.List;

@NoArgsConstructor
@Data
public class TorrentFile {
    /**
     * 文件路径
     */
    public List<String> path;
    /**
     * 文件大小
     */
    public long length;
    /**
     * 文件名
     */
    public String name;
    /**
     * 开始的字节(在整个torrent中的定位
     */
    private long begin;
    /**
     * 结束的字节(整个torrent中的定位
     */
    private long end;

    private RandomAccessFile raf;

    public TorrentFile(String name, long length, long begin) {
        this(List.of(name), length, begin);
    }

    public TorrentFile(List<String> path, long length, long begin) {
        this.path = path;
        this.length = length;
        this.name = path.isEmpty() ? "" : path.get(path.size() - 1);
        this.begin = begin;
        this.end = begin + length;
    }


    @Override
    public String toString() {
        return String.format("TorrentFile{path='%s', size=%d}", getFullPath(), length);
    }

    public String getFullPath() {
        return String.join("/", path);
    }

    public File getFullPath(File parentFile) {
        File temp = parentFile;
        for (String path : path) {
            temp = new File(temp, path);
        }
        return temp;

    }

    /**
     * 写入piece数据
     *
     * @param piece
     */
    public void writePieceData(Piece piece, PieceManager pieceManager) throws IOException {

        MetadataInfo metadataInfo = pieceManager.getMetadataInfo();


        // 计算piece的开始字节和结束字节
        int index = piece.getIndex();


        long pieceLength = metadataInfo.getPieceLength();
        int pieceCount = metadataInfo.getPieceCount();

        // piece在整个torrent中的开始字节
        long pieceBeginInTotal = piece.getIndex() * pieceLength;
        // piece在整个torrent中的结束字节
        long pieceEndInTotal = pieceBeginInTotal + piece.getData().length;
        // 判断是否超出文件范围
        if (pieceBeginInTotal > this.end || pieceEndInTotal < this.begin) {
            return;
        }

        //TODO 定位


        //判断是否是该文件的piece

        //写入文件
        // 保存路径
        File savePath = pieceManager.getSavePath();

        File fullPath = this.getFullPath(savePath);
        //创建父级文件夹
        fullPath.getParentFile().mkdirs();
        //判断文件是否初始化
        if (raf == null) {
            raf = new RandomAccessFile(fullPath, "rw");
            //初始化文件
            raf.setLength(length);
        }


    }
}
