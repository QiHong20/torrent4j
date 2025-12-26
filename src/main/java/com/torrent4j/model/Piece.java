package com.torrent4j.model;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PiecePriority;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * piece对象
 * TODO 防止piece下载中途没资源，导致内存占着， 后面加上缓存byte至本地，添加pause和resume方法，用于暂停和恢复
 */
@Slf4j
public class Piece {
    /**
     * piece索引
     */
    @Getter
    private final int index;
    /**
     * piece 数据
     */
    @Getter
    private byte[] data;
    /**
     * 所属的文件index
     */
    private final List<Integer> belongsFileIndexArr;

    private final Set<Integer> writeenFileIndexSet = new HashSet<>();

    /**
     * 是否已经存储
     */
    private final AtomicBoolean isStore = new AtomicBoolean(false);

    /**
     * 存在于当前peers列表的数量 （所有peer的bitfield 的当前piece的累计
     * peer断开连接回调 -1
     * peer have 回调 +1
     */
    @Getter
    private final AtomicInteger peersHaveAmount = new AtomicInteger(0);

    /**
     * 优先级
     * 默认优先级5 ，越大越高
     */
    @Getter
    @Setter
    private PiecePriority priority = PiecePriority.FIVE;
    /**
     * 当前pieceLength
     */
    @Getter
    private final int length;
    /**
     * 已接收的block
     */
    private final BitSet receivedBlocks;

    /**
     * 正在下载
     */
    private final AtomicBoolean isDownloading = new AtomicBoolean(false);
    /**
     * 下载开始时间
     */
    private final AtomicLong downloadTime = new AtomicLong(0);
    /**
     * 下载结束时间
     */
    @Getter
    private final AtomicLong downloadedTime = new AtomicLong(0);


    /**
     * block 已经请求的map
     */
    @Getter
    private final Map<Integer, String> blockRequestedMap = new ConcurrentHashMap<>();

    /**
     * 是否属于该文件
     */
    public boolean isThisFile(int fileIndex) {
        return belongsFileIndexArr.contains(fileIndex);
    }

    public Piece(int index, int length, List<Integer> belongsFileIndexArr, PiecePriority piecePriority) {
        this.index = index;
        this.data = null;
        this.length = length;
        this.belongsFileIndexArr = belongsFileIndexArr;
        this.priority = piecePriority;
        this.receivedBlocks = new BitSet(getBlockAmount(length));
    }

    public void setIsDownloading() {
        isDownloading.set(true);
        this.downloadTime.set(System.currentTimeMillis());
        this.data = new byte[length];
    }

    public boolean isDownloading() {
        return isDownloading.get();
    }

    public synchronized void setIsStore() {
        this.isStore.set(true);
        this.data = null;

        for (Integer fileIndex : belongsFileIndexArr) {
            this.writtenThisFile(fileIndex);
        }
    }

    /**
     * 获取一个下载的块索引
     */
    public synchronized Integer getNextDownloadBlockIndex() {
        if (this.isComplete()) {
            return null;
        }

        for (int i = 0; i < getBlockAmount(data.length); i++) {
            //已经接收跳过
            if (receivedBlocks.get(i)) {
                continue;
            }
            //正在请求跳过
            if (isBlockRequesting(i)) {
                continue;
            }
            return i;
        }
        return null;
    }

    public void setBlockRequesting(Integer blockIndex, Peer peer) {
        blockRequestedMap.put(blockIndex, peer.getIpPort());
    }

    public boolean isBlockRequesting(Integer blockIndex) {
        return blockRequestedMap.containsKey(blockIndex);
    }

    public void setBlockNotRequest(Integer blockIndex) {
        blockRequestedMap.remove(blockIndex);
    }

//    /**
//     * 二次尝试，
//     */
//    public synchronized Integer getNextDownloadBlockIndexRetry() {
//        if (this.isComplete()) {
//            return null;
//        }
//        //未找到没有的则从blockRequestedMap 中获取最小获取次数的块索引
//        Integer key = Collections.min(blockRequestedMap.entrySet(), Comparator.comparingInt(Map.Entry::getValue)).getKey();
//        blockRequestedMap.put(key, blockRequestedMap.get(key) + 1);
//        return key;
//    }

    /**
     * 返回完成度
     */
    public double getCompletedRate() {
        if (isComplete()) {
            return 1.0;
        }
        if (data == null) {
            return 0.0;
        }
        return receivedBlocks.cardinality() * 1.0 / getBlockAmount(data.length);
    }

    /**
     * 返回完成度
     */
    public long getCompletedBytes() {
        if (isComplete()) {
            return receivedBlocks.length();
        }
        if (data == null) {
            return 0;
        }
        return receivedBlocks.cardinality() * 16L * 1024L;
    }


    /**
     * 存储块数据
     *
     * @param offset    偏移量
     * @param blockData 块数据
     */
    public synchronized void storeBlock(int offset, byte[] blockData) {
        if (isComplete()) {
            log.error("piece：{}:{} 已经完成，异常重复下载：", this.getIndex(), offset / (16 * 1024));
            return;
        }
        System.arraycopy(blockData, 0, data, offset, blockData.length);
        // 标记16KB块为已接收
        receivedBlocks.set(offset / (16 * 1024));
        // 移除已接收的块的请求记录
        blockRequestedMap.remove(offset / (16 * 1024));

    }

    public int getBlockAmount(int pieceLength) {
        return (pieceLength) / (16 * 1024) + (pieceLength % (16 * 1024) == 0 ? 0 : 1);
    }

    public boolean isComplete() {
        // 检查是否所有块都已接收
        if (isStore.get()) {
            return true;
        }
        if (data == null) {
            return false;
        }
        if (data.length == 0) {
            return false;
        }
        return receivedBlocks.cardinality() == (data.length + 16 * 1024 - 1) / (16 * 1024);
    }

    /**
     * 验证piece的hash
     */
    public synchronized boolean verifyHash(byte[] expectedHash) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-1");
            byte[] actualHash = digest.digest(data);
            return Arrays.equals(expectedHash, actualHash);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isWrittenThisFile(int index) {
        return writeenFileIndexSet.contains(index);
    }
    public void writtenThisFile(int index) {
        writeenFileIndexSet.add(index);
    }

    public boolean writtenDone() {
        return writeenFileIndexSet.size() == belongsFileIndexArr.size();
    }

    public boolean isBelongThisFile(int index) {
        return belongsFileIndexArr.contains(index);
    }

    public boolean isWaitWriteThisFile(int index) {
        return belongsFileIndexArr.contains(index) && !writeenFileIndexSet.contains(index);
    }
}
