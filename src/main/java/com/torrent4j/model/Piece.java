package com.torrent4j.model;

import com.torrent4j.enums.FilePriority;
import com.torrent4j.enums.PiecePriority;
import com.torrent4j.utils.TorrentUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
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
     * 所属的文件index
     */
    private final List<Integer> belongsFileIndexArr;

    private final Set<Integer> writeenFileIndexSet = new HashSet<>();

    private Map<Integer, byte[]> blockDataMap;

    /**
     * 是否已经存储
     */
    private final AtomicBoolean isStore = new AtomicBoolean(false);

    /**
     * 存在于当前peers列表的数量 （所有peer的bitfield 的当前piece的累计
     * peer断开连接回调 -1
     * peer have 回调 +1
     * peer haveAll 回调+1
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
     * 当前 pieceLength
     */
    @Getter
    private final int length;
    /**
     * 已接收的 block
     */
    private final BitSet receivedBlocks;
    /**
     * block 数量
     */
    private final int blockAmount;

    /**
     * 正在下载
     */
    private final AtomicBoolean isDownloading = new AtomicBoolean(false);
    /**
     * 下载开始时间
     */
    private final AtomicLong downloadStartTime = new AtomicLong(0);
    /**
     * 下载结束时间
     */
    private final AtomicLong downloadDoneTime = new AtomicLong(0);


    /**
     * block 已经请求的map
     * key: blockIndex
     * value: 请求时间
     */
    @Getter
    private final Map<Integer, Long> blockRequestedMap = new ConcurrentHashMap<>();


    private final MetadataInfo metadataInfo;

    /**
     * 是否属于该文件
     */
    public boolean isThisFile(int fileIndex) {
        return belongsFileIndexArr.contains(fileIndex);
    }

    public Piece(int index, int length, List<Integer> belongsFileIndexArr, PiecePriority piecePriority, MetadataInfo metadataInfo) {
        this.index = index;
//        this.data = null;
        this.length = length;
        this.belongsFileIndexArr = belongsFileIndexArr;
        this.priority = piecePriority;
        this.blockAmount = TorrentUtils.getBlockAmount(length);
        this.receivedBlocks = new BitSet(this.blockAmount);
        this.blockDataMap = new ConcurrentHashMap<>(this.blockAmount);
        this.metadataInfo = metadataInfo;
    }

    public void reInit() {
        this.receivedBlocks.clear();
        this.blockDataMap = new ConcurrentHashMap<>(this.blockAmount);
    }

    public long blockCacheBytes() {
        return blockDataMap.values().stream()
                .mapToInt(v -> v.length)
                .sum();
    }

    public Map<Integer, byte[]> getBlockDataMap() {
        return blockDataMap;
    }

    public void setIsDownloading() {
        isDownloading.set(true);
        this.downloadStartTime.set(System.currentTimeMillis());

//        this.data = new byte[length];
    }

    public void setIsDownloadDone() {
        isDownloading.set(false);
        this.downloadDoneTime.set(System.currentTimeMillis());
    }

    public boolean isDownloading() {
        return isDownloading.get();
    }

    public synchronized void setIsStore() {
        this.isStore.set(true);
        this.blockDataMap = null;

        for (Integer fileIndex : belongsFileIndexArr) {
            this.writtenThisFile(fileIndex);
        }
    }

    public synchronized boolean isStore() {
        return this.isStore.get();
    }

    /**
     * 重复请求的超时时间
     *
     * @return
     */
    private int getRepeatTimeout() {
        switch (priority) {
            case SEVEN, THREE:
                return 5000;
            default:
                return 30000;

        }
    }
    /**
     * 获取一个下载的块索引
     *
     */
    public Integer getNextDownloadBlockIndex(Peer peer) {
        if (this.isComplete()) {
            return null;
        }

        for (int i = 0; i < this.blockAmount; i++) {
            //已经接收跳过
            if (receivedBlocks.get(i)) {
                continue;
            }
            //正在请求跳过
            if (isBlockRequesting(i, getRepeatTimeout())) {
                continue;
            }
            setBlockRequesting(i, peer);
            return i;
        }
        return null;
    }

    public void setBlockRequesting(Integer blockIndex, Peer peer) {
        blockRequestedMap.put(blockIndex, System.currentTimeMillis());
    }

    public boolean isBlockRequesting(Integer blockIndex, int canRepeatTimeout) {
        boolean b = blockRequestedMap.containsKey(blockIndex);
        if (!b) {
            return false;
        } else {
            long requestTime = blockRequestedMap.get(blockIndex);
            // 检查是否超过n秒未响应
            if (System.currentTimeMillis() - requestTime > canRepeatTimeout) {
                return false;
            }
            return true;
        }
    }

    public void setBlockNotRequest(Integer blockIndex) {
        blockRequestedMap.remove(blockIndex);
    }

    /**
     * 返回完成度
     */
    public double getCompletedRate() {
        if (isComplete()) {
            return 1.0;
        }
        return receivedBlocks.cardinality() * 1.0 / this.blockAmount;
    }

    /**
     * 返回完成度
     */
    public long getCompletedBytes() {
        if (isComplete()) {
            return length;
        }

        return blockDataMap.values().stream()
                .mapToInt(v -> v.length)
                .sum();
    }


    /**
     * 存储块数据
     *
     * @param blockIndex blockIndex
     * @param blockData  块数据
     */
    public synchronized void storeBlock(int blockIndex, byte[] blockData) {
        if (isComplete()) {
            return;
        }
        if (receivedBlocks.get(blockIndex)) {
            return;
        }
        blockDataMap.put(blockIndex, blockData);

        // 标记16KB块为已接收
        receivedBlocks.set(blockIndex);
        // 移除已接收的块的请求记录
        blockRequestedMap.remove(blockIndex);

    }


    public boolean isComplete() {
        // 检查是否所有块都已接收
        if (isStore.get()) {
            return true;
        }
//        if (data == null) {
//            return false;
//        }
//        if (data.length == 0) {
//            return false;
//        }
        return receivedBlocks.cardinality() == this.blockAmount;
    }

    public boolean isDownloadDone() {
        return receivedBlocks.cardinality() == this.blockAmount;
    }

    /**
     * 验证 piece的hash
     */
    public synchronized boolean verifyHash(byte[] expectedHash) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-1");

            byte[] actualHash = digest.digest(getData());
            return Arrays.equals(expectedHash, actualHash);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isWrittenThisFile(int index) {
        return writeenFileIndexSet.contains(index);
    }

    public void writtenThisFile(int fileIndex) {
        writeenFileIndexSet.add(fileIndex);
    }

    public void writtenAllFile() {
        for (Integer fileIndex : belongsFileIndexArr) {
            this.writtenThisFile(fileIndex);
        }
    }

    public boolean writtenDone() {
        return writeenFileIndexSet.size() == belongsFileIndexArr.stream().filter(v -> metadataInfo.getFiles().get(v).getPriority() != FilePriority.IGNORE).count();
    }

    public boolean isBelongThisFile(int index) {
        return belongsFileIndexArr.contains(index);
    }

    /**
     * 是否属于多个文件
     */
    public boolean isBelongMoreFile() {
        return belongsFileIndexArr.size() > 1;
    }

    public boolean isWaitWriteThisFile(int index) {
        return belongsFileIndexArr.contains(index) && !writeenFileIndexSet.contains(index);
    }

    public byte[] getData() {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            for (int i = 0; i < this.blockAmount; i++) {
                byte[] blockData = blockDataMap.get(i);
                if (blockData == null || blockData.length == 0) {
                    throw new RuntimeException("异常情况，byte为空");
                }
                baos.write(blockData);
            }
            return baos.toByteArray();
        } catch (Exception e) {
            log.error("error is", e);
            throw new RuntimeException(e);
        }
    }

    public Long getDownloadDurationTime() {
        return downloadDoneTime.get() - downloadStartTime.get();
    }
}
