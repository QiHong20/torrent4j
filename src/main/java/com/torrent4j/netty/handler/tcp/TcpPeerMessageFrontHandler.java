package com.torrent4j.netty.handler.tcp;

import com.torrent4j.model.Peer;
import com.torrent4j.model.PeerSessionManager;
import com.torrent4j.model.message.receive.TorrentReceiveKeepAliveMessage;
import com.torrent4j.model.message.receive.TorrentReceiveMessage;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Slf4j
public class TcpPeerMessageFrontHandler extends ByteToMessageDecoder {
    //缓存下消息长度。Rc4解密是按照顺序的。只能读一次
    private Integer length;

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {

        Peer peer = PeerSessionManager.getPeer(ctx.channel());
        // 处理消息 消息从4字节开始
        //All later integers sent in the protocol are encoded as four bytes big-endian.
        //https://www.bittorrent.org/beps/bep_0003.html
        while (in.readableBytes() >= 4) {

            if (length == null) {
                // 读取消息长度
                byte[] lengthBytes = new byte[4];
                in.readBytes(lengthBytes);
                lengthBytes = peer.decrypt(lengthBytes);
                length = ByteUtils.bytes2Int(lengthBytes);
            }
            in.markReaderIndex();
            if (length == 0) {
                // Keep-alive消息，忽略
                peer.onMessage(new TorrentReceiveKeepAliveMessage(peer));

                length = null;
                continue;
            } else if (length < 0) {
                log.error("peer:{}异常情况，长度小于0", peer.getIpPort());
                peer.closeConnection();
                return;
            }
            //防止大数据攻击
            else if (length > 655360) {
                log.error("异常情况 peer:{},length>655360", peer != null ? peer.getIpPort() : "");
                peer.closeConnection();
                return;
            }

            if (in.readableBytes() < length) {
                // 数据不完整，重置并等待更多数据
                in.resetReaderIndex();
//                log.debug("复位后 in 引用计数: {}", in.refCnt()); // 打印计数
                break;
            }

            byte[] payload = new byte[length];
            in.readBytes(payload);

            TorrentReceiveMessage receiveMessage = TorrentReceiveMessage.decodeMessage(peer, payload);

            peer.onMessage(receiveMessage);
            length = null;
        }


    }
}
