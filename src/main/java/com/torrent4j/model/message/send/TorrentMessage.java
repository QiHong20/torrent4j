package com.torrent4j.model.message.send;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * 发送的消息
 */
@Slf4j
public abstract class TorrentMessage {

    /**
     * 消息类型
     */

    @Getter
    protected final PeerMessageTypeEnum type;
    @Getter
    protected final Peer peer;

    public String getChineseDesc() {
        return type.getChineseDesc();
    }


    protected byte[] encrypt(byte[] data) {
        if (peer.getPeerMessageEncryption() == null) {
            return data;
        } else if (peer.getPeerMessageEncryption().isRc4() || peer.getPeerMessageEncryption().isPlainText()) {
            return peer.getPeerMessageEncryption().encrypt(data);
        } else {
            log.error("未知的加密模式selectedCryptoMode:{}", peer.getPeerMessageEncryption().getSelectedCryptoMode());
            throw new RuntimeException("未知的加密模式");
        }
    }

    protected boolean isRc4() {
        if (peer.getPeerMessageEncryption() == null) {
            return false;
        }
        return peer.getPeerMessageEncryption().isRc4();
    }

    protected boolean isPlainText() {
        if (peer == null) {
            return false;
        }
        return peer.getPeerMessageEncryption().isPlainText();
    }

    protected ByteBuf encrypt(ByteBuf data) {
        if (peer.getPeerMessageEncryption() == null) {
            return data;
        } else if (peer.getPeerMessageEncryption().isRc4() || peer.getPeerMessageEncryption().isPlainText()) {
            byte[] data1 = ByteUtils.byteBuf2Bytes(data);
            byte[] encrypt = peer.getPeerMessageEncryption().encrypt(data1);
            return Unpooled.wrappedBuffer(encrypt);
        } else {
            log.error("未知的加密模式selectedCryptoMode:{}", peer.getPeerMessageEncryption().getSelectedCryptoMode());
            throw new RuntimeException("未知的加密模式");
        }
    }

    public TorrentMessage(Peer peer, PeerMessageTypeEnum type) {
        this.peer = peer;
        this.type = type;
    }

    public abstract ByteBuf toMessage();
}
