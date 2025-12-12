package com.torrent4j.handler;

import com.torrent4j.contants.MetadataExtendContants;
import com.torrent4j.dht.model.Peer;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.PeerMessageEncode;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import io.netty.buffer.ByteBuf;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Slf4j
public class PeerHandler {
    private final Peer peer;

    public PeerHandler(Peer peer) {
        this.peer = peer;
    }


    /**
     * 扩展协议消息
     * 扩展协议 metadata
     * 参考资料https://www.bittorrent.org/beps/bep_0010.html
     *
     * @param payload subType 后面的具体数据
     */
    public void onMetadataExtendMessage(byte[] payload) {
        if (peer.getChannel() == null || !peer.getChannel().isActive()) {
            return;
        }


        int subType = payload[0];
        byte[] data = new byte[payload.length - 1];
        System.arraycopy(payload, 1, data, 0, data.length);
        switch (subType) {
            // 0 = 扩展握手
            case 0:
                // 保存metadata握手信息
                this.handleMetadataHandShakeMessage(data);

                this.checkAndSetStatus();
                break;

            default:
                //我方的metadata消息类型
                if (Objects.equals(subType, MetadataExtendContants.utMetadataId)) {
                    List<ByteBuf> byteBufList = this.onMetadataExtendOperationMessage(data);
                    if (byteBufList != null) {
                        for (ByteBuf buf : byteBufList) {
                            this.write(buf);
                        }
                        this.flush();
                    }
                    peer.requestMorePiece();
                } else if (Objects.equals(subType, MetadataExtendContants.utPex)) {
                    log.debug("收到utPex消息");
                    // 处理utPex
                    peer.onPexMessage(data);
                } else {
                    log.debug("未知metadata消息类型: {}", subType);
                }
                break;
        }

    }


    /**
     * 处理接受到的 Metadata 操作请求（请求、数据、reject) <br>
     * metadata 获取到后 metadatainfo !=null
     *
     * @param data 数据Bencode包
     */
    public List<ByteBuf> onMetadataExtendOperationMessage(byte[] data) {

        BEncodeElement decode = BEncodeParser.decode(data);
        if (decode instanceof DictBEncodeElement infoMap) {
            if (infoMap.containsKey("msg_type")) {
                Integer msgType = BEncodeParser.getInt(infoMap, "msg_type");
                Integer pieceIndex = BEncodeParser.getInt(infoMap, "piece");
                //参考资料https://www.bittorrent.org/beps/bep_0009.html
                switch (msgType) {
                    // 请求 request
                    case 0 -> this.onMetadataPieceRequestMessage(pieceIndex);
                    case 1 -> {
                        return this.onMetadataPieceDataMessage(infoMap, pieceIndex);
                    }
                    case 2 -> {
                        // 拒绝 reject
                        log.info("收到拒绝 Metadata请求: piece: {}，bencode :{}", pieceIndex, new String(data));
                        return null;
                    }
                    default -> log.info("收到未知的 Metadata请求: {}", decode);
                }
            } else {
                log.info("收到未知的 Metadata请求: {}", decode);
            }
        } else {
            log.info("收到未知的 Metadata请求: {}", decode);
        }
        return null;
    }

    /**
     * 收到metadata pieceData 消息
     */
    private List<ByteBuf> onMetadataPieceDataMessage(DictBEncodeElement infoMap, Integer pieceIndex) {
        //数据 data
        long totalSize = BEncodeParser.getLong(infoMap, "total_size");
        log.info("收到 Metadata piece: piece Index: {},totalSize:{}", pieceIndex, totalSize);
        byte[] pieceBytes = infoMap.getRestBytes();
        //缓存分片数据
        peer.getMetadataPieceManager().onMetadataPieceData(pieceIndex, pieceBytes, peer);
        if (peer.getMetadataInfo() != null) {
            //发送请求piece消息
            return peer.getPieceManager().getRequestPieceMessages(peer);
        } else {
            return null;
        }
    }

    /**
     * 处理 Metadata piece 请求
     *
     * @param pieceIndex 请求的pieceIndex
     */
    private void onMetadataPieceRequestMessage(Integer pieceIndex) {

        log.info("peer:{} 请求metadata piece data，pieceIndex is {}", peer.getIp(), pieceIndex);
        if (peer.getMetadataInfo() == null) {
            this.writeAndFlush(PeerMessageEncode.createMetadataRejectMessage(peer, pieceIndex));
            return;
        }


        byte[] data = peer.getMetadataInfo().getMetadata().getData();
        byte[] pieceData = Arrays.copyOfRange(data, pieceIndex * (16 * 1024), Math.min(((pieceIndex + 1) * (16 * 1024)), data.length));
        this.writeAndFlush(PeerMessageEncode.createMetadataPieceMessage(peer, pieceIndex, pieceData));


    }

    /**
     * 处理Metadata握手消息
     *
     * @param data subType后面的具体数据块
     */
    private void handleMetadataHandShakeMessage(byte[] data) {
        BEncodeElement decode = BEncodeParser.decode(data);
        log.info("收到Metadata消息: ");

        // peer的metadata信息保存
        if (decode instanceof DictBEncodeElement dictBEncodeElement) {


            Integer e = BEncodeParser.getInt(dictBEncodeElement, "e");
            peer.getMetadataExtendInfo().setE(e);
            log.info("peer 加密类型={}", e);

            peer.getMetadataExtendInfo().setV(BEncodeParser.getString(dictBEncodeElement, "v", StandardCharsets.UTF_8));
            log.info("peer v={}", peer.getMetadataExtendInfo().getV());
            peer.getMetadataExtendInfo().setMetadataSize(BEncodeParser.getInt(dictBEncodeElement, "metadata_size"));

            log.info("peer metadata_size={}", peer.getMetadataExtendInfo().getMetadataSize());

            peer.getMetadataExtendInfo().setReqq(BEncodeParser.getInt(dictBEncodeElement, "reqq"));
            log.info("peer reqq={}", peer.getMetadataExtendInfo().getReqq());

            if (dictBEncodeElement.get("m") instanceof DictBEncodeElement mDictBEncodeElement) {

                peer.getMetadataExtendInfo().setUtMetadata(BEncodeParser.getInt(mDictBEncodeElement, "ut_metadata"));
                log.info("peer utMetadata={}", peer.getMetadataExtendInfo().getUtMetadata());

                peer.getMetadataExtendInfo().setUtPex(BEncodeParser.getInt(mDictBEncodeElement, "ut_pex"));
                log.info("peer utPex={}", peer.getMetadataExtendInfo().getUtPex());
            }
            peer.metadataHandShakeReceived();
        }
        if (!peer.isMetadataHandShakeDone()) {
            if (peer.isSupportMetadataExtension()) {
                // 发送metadata扩展信息
                this.writeAndFlush(PeerMessageEncode.createMetadataHandshakeMessage(peer));
            }
        }
    }


    /**
     * 检测是否需要修改非阻塞和感兴趣
     */
    private void checkAndSetStatus() {
        if (!peer.isMetadataHandShakeDone()) {
            return;
        }
        peer.sendInitMessage();


        if (peer.getMetadataInfo() == null) {

            List<ByteBuf> requestMetadataPieceMessages = peer.getMetadataPieceManager().getRequestMetadataPieceMessages(peer);

            for (ByteBuf byteBuf : requestMetadataPieceMessages) {
                this.write(byteBuf);
            }
            this.flush();
        }


    }

    private void writeAndFlush(ByteBuf data) {
        if (peer.getChannel() == null || !peer.getChannel().isActive()) {
            return;
        }
        peer.getChannel().writeAndFlush(data);
    }

    private void write(ByteBuf data) {
        if (peer.getChannel() == null || !peer.getChannel().isActive()) {
            return;
        }
        peer.getChannel().write(data);
    }

    private void flush() {
        if (peer.getChannel() == null || !peer.getChannel().isActive()) {
            return;
        }
        peer.getChannel().flush();
    }
}
