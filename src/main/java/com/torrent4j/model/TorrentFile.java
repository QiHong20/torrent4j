package com.torrent4j.model;

import com.torrent4j.enums.FilePriority;
import com.torrent4j.manager.PieceManager;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.List;

@Slf4j
public class TorrentFile {

    @Getter
    private final int index;
    /**
     * 文件路径
     */
    private List<String> path;
    /**
     * 文件大小
     */
    @Getter
    private long length;
    /**
     * 文件名
     */
    private String name;
    /**
     * 开始的字节(在整个torrent中的定位
     */
    @Getter
    private final long beginOfTorrent;
    /**
     * 结束的字节(整个torrent中的定位
     */
    @Getter
    private final long endOfTorrent;
    /**
     * 已写字节
     */
    private long writtenBytes = 0;
    /**
     * 下载优先级
     */
    @Setter
    @Getter
    private FilePriority priority = FilePriority.TWO;

    @Getter
    private RandomAccessFile raf;
    @Setter
    @Getter
    private boolean isCompleted=false;

    private boolean isSingleFile = false;

    public TorrentFile(int index,String name, long length, long beginOfTorrent) {

        this(index,List.of(name), length, beginOfTorrent);
        this.isSingleFile = true;
    }

    public TorrentFile(int index,List<String> path, long length, long beginOfTorrent) {
        this.index = index;
        this.path = path;
        this.length = length;
        this.name = path.isEmpty() ? "" : path.get(path.size() - 1);
        this.beginOfTorrent = beginOfTorrent;
        this.endOfTorrent = beginOfTorrent + length;
        this.isSingleFile = false;

    }


    @Override
    public String toString() {
        return String.format("TorrentFile{path='%s', size=%d}", getFullPath(), length);
    }

    public String getFullPath() {
        return String.join("/", path);
    }

    public File getFullPath(File parentFile, String torrentName) {
        File temp = this.isSingleFile ? parentFile : new File(parentFile, torrentName);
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
        if (piece.isWrittenThisFile(this.getIndex())) {
            return;
        }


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
        if (pieceBeginInTotal > this.endOfTorrent || pieceEndInTotal < this.beginOfTorrent) {
            return;
        }

        if (writtenBytes >= this.length) {
            log.error("文件已写入完毕,异常");
        }

        //判断是否是该文件的piece

        //写入文件
        // 保存路径
        File savePath = pieceManager.getSavePath();

        File fullPath = this.getFullPath(savePath, metadataInfo.getName());
        //创建父级文件夹
        fullPath.getParentFile().mkdirs();


        //判断文件是否初始化
        if (raf == null) {
            raf = new RandomAccessFile(fullPath, "rw");
            //初始化文件
            raf.setLength(length);
        }

        // 定位

        long fileSeek = this.beginOfTorrent > pieceBeginInTotal ? 0 : (pieceBeginInTotal - this.beginOfTorrent);

        //可能一部分是该文件。另一部分是下一个文件
        int pieceOffset = Math.toIntExact(this.beginOfTorrent > pieceBeginInTotal ? (this.beginOfTorrent - pieceBeginInTotal) : 0);
        int len = (int) (Math.min(this.endOfTorrent, pieceEndInTotal) - Math.max(pieceBeginInTotal, this.beginOfTorrent));
        raf.seek(fileSeek);
        raf.write(piece.getData(), pieceOffset, len);
        piece.writtenThisFile(this.index);
        this.writtenBytes += len;
        if (this.writtenBytes >= this.length) {
            raf.close();
            raf = null;
        }
    }
}
