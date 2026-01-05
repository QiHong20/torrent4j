package com.torrent4j.model.message.send;

import com.torrent4j.contants.MetadataExtendContants;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.enums.ServerEncryptionMode;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.NetUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Slf4j
public class TorrentMetadataHandshakeMessage extends TorrentMessage {


    public TorrentMetadataHandshakeMessage(Peer peer) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION);

    }

    @Override
    public String getChineseDesc() {
        return super.getChineseDesc() + "[握手]";
    }

    @Override
    public ByteBuf toMessage() {
        // -------------------------- 1. 定义扩展握手的核心参数 --------------------------
        // 1.1 自定义 ut_metadata 子类型 ID（建议用 1/2/3，和主流客户端对齐）
        // 1.2 客户端版本标识（可选，便于对方识别）
        String clientVersion = "jTorrent 0.0.1";


        // -------------------------- 2. 构建 BEP-10 扩展握手的 Bencode 字典 --------------------------
        // 遵循 BEP-10 规范：{"m": {"ut_metadata": 子类型ID}, "v": 客户端版本}
        Map<String, Object> handshakeDict = new HashMap<>();
        Map<String, Integer> extMap = new HashMap<>();
        extMap.put("ut_metadata", (int) MetadataExtendContants.utMetadataId); // 核心：声明支持 ut_metadata 扩展

        //是否启用utPex
        if (peer.getTask().getTaskManager().getTaskManagerConfig().isEnableUtPex()) {
            extMap.put("ut_pex", (int) MetadataExtendContants.utPex); // 核心：声明支持 ut_pex 扩展
        }
        if (peer.getTask().getTaskManager().getServerEncryptionMode() == ServerEncryptionMode.NOT_ENCRYPTION) {
            handshakeDict.put("e", 0);
        } else {
            handshakeDict.put("e", 1);
        }


        handshakeDict.put("m", extMap);
        handshakeDict.put("p", 5000);
        //最多10个分片请求
        handshakeDict.put("reqq", 512);
        //是否纯做种
        handshakeDict.put("upload_only", 0);
        handshakeDict.put("v", clientVersion.getBytes(StandardCharsets.UTF_8));
        handshakeDict.put("yourip", NetUtils.parseIpToBytes(peer.getIp()));

        // 如果有metadata，则添加metadataSize
        MetadataInfo metaInfo = peer.getMetadataInfo();
        if (metaInfo != null) {
            handshakeDict.put("metadata_size", metaInfo.getMetadataSize());
        }
        byte[] handshakeBody = BEncodeParser.encode(handshakeDict);
        // -------------------------- 4. 封装 BEP-3 标准消息结构 --------------------------
        // BEP-3 结构：4字节长度前缀（大端） + 1字节 Type(20) + 1字节 子类型(0) + Bencode 负载
        // 计算总长度：Type(1) + 子类型(1) + Bencode 负载长度
        int totalPayloadLength = 1 + 1 + handshakeBody.length;
        ByteBuf buf = Unpooled.buffer();
        // 4.1 写入 4 字节大端序长度前缀（BEP-3 核心规则）
        buf.writeInt(totalPayloadLength);
        // 4.2 写入 1 字节扩展消息 Type（固定 20，BEP-10 规范）
        buf.writeByte(20);
        // 4.3 写入 1 字节扩展子类型（0 = 扩展握手，BEP-10 规范）
        buf.writeByte(0);
        // 4.4 写入 Bencode 编码的扩展握手负载
        buf.writeBytes(handshakeBody);

//        log.debug("Metadata 扩展握手消息发送 | ut_metadata子类型={} | Bencode={}", MetadataExtendContants.utMetadataId, new String(handshakeBody));
        return this.encrypt(buf);

    }
}
