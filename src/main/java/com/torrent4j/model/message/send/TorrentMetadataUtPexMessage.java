package com.torrent4j.model.message.send;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.model.UtPexNode;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * utPex 消息
 * <a href="https://www.bittorrent.org/beps/bep_0011.html">协议参考</a>
 */
@Slf4j
public class TorrentMetadataUtPexMessage extends TorrentMessage {

    private final List<UtPexNode> nodeList;


    @Override
    public String getChineseDesc() {
        return super.getChineseDesc() + "[metadata utPex数据]";
    }


    public TorrentMetadataUtPexMessage(Peer peer, List<UtPexNode> nodeList) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION);
        this.nodeList = nodeList;

    }

    @Override
    public ByteBuf toMessage() {
        Map<String, Object> map = new HashMap<>();
        List<UtPexNode> ipv4 = nodeList.stream().filter(UtPexNode::isIpv4).toList();
        List<UtPexNode> ipv6 = nodeList.stream().filter(UtPexNode::isIpv6).toList();

        map.put("added", ByteUtils.concat(ipv4.stream().map(v -> ByteUtils.concat(v.getIpBytes(), v.getPortBytes())).toList()));
        map.put("added.f", ByteUtils.concatByteList(ipv4.stream().map(UtPexNode::getFlag).toList()));

        map.put("added6", ByteUtils.concat(ipv6.stream().map(v -> ByteUtils.concat(v.getIpBytes(), v.getPortBytes())).toList()));
        map.put("added6.f", ByteUtils.concatByteList(ipv6.stream().map(UtPexNode::getFlag).toList()));

//        map.put("dropped", peer.getMetadataInfo().getMetadataSize());
//        map.put("dropped6", peer.getMetadataInfo().getMetadataSize());

        byte[] encode = BEncodeParser.encode(map);

        return this.encrypt(Unpooled.buffer()
                .writeInt(2 + encode.length)
                .writeByte(20)
                .writeByte(peer.getMetadataExtendInfo().getUtPex())
                .writeBytes(encode));
    }
}
