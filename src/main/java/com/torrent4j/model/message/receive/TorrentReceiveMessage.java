package com.torrent4j.model.message.receive;

import com.torrent4j.contants.MetadataExtendContants;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;
import java.util.Objects;

@Slf4j
public abstract class TorrentReceiveMessage {

    /**
     * 消息类型
     */

    @Getter
    protected final PeerMessageTypeEnum type;
    @Getter
    protected final Peer peer;

    @Getter
    private final byte[] originalPayload;

    public String getChineseDesc() {
        return type.getChineseDesc();
    }


    public TorrentReceiveMessage(Peer peer, PeerMessageTypeEnum type, byte[] payload) {
        this.peer = peer;
        this.type = type;
        this.originalPayload = payload;
    }


    public static TorrentReceiveMessage decodeMessage(Peer peer, byte[] payload) {
        byte messageType = peer.decrypt(new byte[]{payload[0]})[0];
        payload = Arrays.copyOfRange(payload, 1, payload.length);
        switch (PeerMessageTypeEnum.getByType(messageType)) {
            case CHOKE -> {
                return new TorrentReceiveChokeMessage(peer, payload);
            }
            case UNCHOKE -> {
                return new TorrentReceiveUnChokeMessage(peer, payload);
            }
            case INTERESTED -> {
                return new TorrentReceiveInterestedMessage(peer, payload);
            }
            case NOT_INTERESTED -> {
                return new TorrentReceiveNotInterestedMessage(peer, payload);
            }
            case HAVE -> {
                return new TorrentReceiveHaveMessage(peer, payload);
            }
            case BITFIELD -> {
                return new TorrentReceiveBitfieldMessage(peer, payload);
            }
            case REQUEST -> {
                return new TorrentReceiveRequestMessage(peer, payload);
            }
            case PIECE -> {
                return new TorrentReceivePieceMessage(peer, payload);
            }
            case CANCEL -> {
                return new TorrentReceiveCancelMessage(peer, payload);
            }
            case PORT -> {
                return new TorrentReceivePortMessage(peer, payload);
            }
            case SUGGEST -> {
                return new TorrentReceiveSuggestMessage(peer, payload);
            }
            case HAVE_ALL -> {
                return new TorrentReceiveHaveAllMessage(peer, payload);
            }
            case HAVE_NONE -> {
                return new TorrentReceiveHaveNoneMessage(peer, payload);
            }
            case REJECT -> {
                return new TorrentReceiveRejectMessage(peer, payload);
            }
            case ALLOWED_FAST -> {
                return new TorrentReceiveAllowFastMessage(peer, payload);
            }
            case METADATA_EXTENSION -> {
                byte subType = peer.decrypt(new byte[]{payload[0]})[0];
                switch (subType) {
                    case 0 -> {
                        return new TorrentReceiveMetadataHandshakeMessage(peer, Arrays.copyOfRange(payload, 1, payload.length));
                    }
                    default -> {
                        //我方的metadata消息类型
                        //请求metadataPiece
                        if (Objects.equals(subType, MetadataExtendContants.utMetadataId)) {
                            return wrapMetadataMessage(peer, Arrays.copyOfRange(payload, 1, payload.length));
                        } else if (Objects.equals(subType, MetadataExtendContants.utPex)) {
                            log.debug("收到utPex消息，{}：{}", peer.getIp(), peer.getPort());
                            return new TorrentReceiveMetadataUtPexMessage(peer, Arrays.copyOfRange(payload, 1, payload.length));
                        } else {
                            log.error("未知metadata消息类型: {}", subType);
                        }
                        throw new RuntimeException("未知的metadata消息类型" + subType);
                    }
                }


            }
            default -> throw new RuntimeException("未知的类型" + messageType);
        }

    }

    private static TorrentReceiveMessage wrapMetadataMessage(Peer peer, byte[] bytes) {
        byte[] decrypt = peer.decrypt(bytes);
        BEncodeElement decode = BEncodeParser.decode(decrypt);
        if (decode instanceof DictBEncodeElement infoMap) {
            if (infoMap.containsKey("msg_type")) {
                Integer msgType = BEncodeParser.getInt(infoMap, "msg_type");
                Integer pieceIndex = BEncodeParser.getInt(infoMap, "piece");
                //参考资料https://www.bittorrent.org/beps/bep_0009.html
                switch (msgType) {
                    // 请求 request
                    case 0 -> {
                        return new TorrentReceiveMetadataRequestPieceMessage(peer, bytes, infoMap, msgType, pieceIndex);
                    }
                    case 1 -> {
                        return new TorrentReceiveMetadataPieceDataMessage(peer, bytes, infoMap, msgType, pieceIndex);
                    }
                    case 2 -> {
                        // 拒绝 reject
                        log.info("收到拒绝 Metadata请求: piece: {}，infoMap :{}", pieceIndex, infoMap);
                        return new TorrentReceiveMetadataRejectMessage(peer, bytes, pieceIndex);
                    }
                    default -> log.info("收到未知的 Metadata请求: {}", decode);
                }
            } else {
                log.info("收到未知的 Metadata请求: {}", decode);
            }
        } else {
            log.info("收到未知的 Metadata请求: {}", decode);
        }
        throw new RuntimeException("未知的消息");
    }

    protected byte[] decrypt(byte[] data) {
        if (peer.getPeerMessageEncryption() == null) {
            return data;
        } else if (peer.getPeerMessageEncryption().isRc4() || peer.getPeerMessageEncryption().isPlainText()) {
            return peer.getPeerMessageEncryption().decrypt(data);
        } else {
            log.error("未知的加密模式selectedCryptoMode:{}", peer.getPeerMessageEncryption().getSelectedCryptoMode());

            throw new RuntimeException("未知的加密模式");
        }
    }


    protected boolean isRc4() {
        return peer.getPeerMessageEncryption().isRc4();
    }

    protected boolean isPlainText() {
        if (peer.getPeerMessageEncryption() == null) {
            return false;
        }
        return peer.getPeerMessageEncryption().isPlainText();
    }


}
