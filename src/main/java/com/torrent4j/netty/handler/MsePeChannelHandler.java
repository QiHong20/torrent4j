package com.torrent4j.netty.handler;

import com.torrent4j.encryption.MsePeConstants;
import com.torrent4j.encryption.MsePeHandshaker;
import com.torrent4j.encryption.Rc4Cipher;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty 通道处理器（集成 MSE/PE 加密握手）
 */
@Slf4j
public class MsePeChannelHandler extends ChannelInboundHandlerAdapter {
    private final MsePeHandshaker.Role role;
    private final byte[] infoHash; // 种子 infoHash（20 字节）
    private MsePeHandshaker handshaker;
    private volatile boolean handshakeCompleted = false;

    // 加密相关对象（握手成功后初始化）
    private int cryptoMode;
    private Rc4Cipher outboundCipher;
    private Rc4Cipher inboundCipher;

    /**
     * 构造函数
     *
     * @param role     角色（CLIENT/SERVER）
     * @param infoHash 种子 infoHash（20 字节）
     */
    public MsePeChannelHandler(MsePeHandshaker.Role role, byte[] infoHash) {
        this.role = role;
        this.infoHash = infoHash;
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        // 通道激活时初始化握手器
        this.handshaker = new MsePeHandshaker(role, infoHash, ctx, new MsePeHandshaker.MsePeHandshakeCallback() {
            @Override
            public void onSuccess(int cryptoMode, Rc4Cipher outboundCipher, Rc4Cipher inboundCipher, byte[] initialData) {
                handshakeCompleted = true;
                MsePeChannelHandler.this.cryptoMode = cryptoMode;
                MsePeChannelHandler.this.outboundCipher = outboundCipher;
                MsePeChannelHandler.this.inboundCipher = inboundCipher;

                // 处理初始数据（如 BT 标准握手消息）
                if (initialData.length > 0) {
                    handleInitialData(initialData);
                }

                log.info("MSE/PE handshake success, crypto mode: " + (cryptoMode == MsePeConstants.CRYPTO_RC4 ? "RC4" : "Plaintext"));
            }

            @Override
            public void onFailure(Throwable cause) {
                System.err.println("MSE/PE handshake failed: " + cause.getMessage());
                ctx.close();
            }
        });

        // Client 角色主动发起握手
        if (role == MsePeHandshaker.Role.CLIENT) {
            //发起握手
            handshaker.startHandshake();
        }

        super.channelActive(ctx);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        ByteBuf data = (ByteBuf) msg;
        try {
            if (!handshakeCompleted) {
                // 握手未完成，交给握手器处理
                handshaker.handleReceivedData(data);
            } else {
                // 握手完成，按加密模式处理数据
                handleEncryptedData(data);
            }
        } finally {
            data.release(); // 释放 ByteBuf
        }
    }

    /**
     * 处理加密数据（握手成功后）
     */
    private void handleEncryptedData(ByteBuf data) {
        byte[] rawData = new byte[data.readableBytes()];
        data.readBytes(rawData);

        // 解密数据（RC4 模式）
        byte[] decryptedData;
        if (cryptoMode == MsePeConstants.CRYPTO_RC4) {
            decryptedData = inboundCipher.encrypt(rawData);
        } else {
            decryptedData = rawData; // 明文模式直接透传
        }

        // 后续处理解密后的 BT 协议消息（如交给 BT 协议处理器）
        log.info("Received encrypted data (decrypted length: " + decryptedData.length + ")");
        // TODO: 转发给 BT 协议处理器（如握手、Piece 请求等）
    }

    /**
     * 处理初始数据（如 BT 标准握手消息）
     */
    private void handleInitialData(byte[] initialData) {
        log.info("Received initial data (length: " + initialData.length + ")");
        // TODO: 处理 BT 标准握手消息（如验证 infoHash、Peer ID 等）
    }

    /**
     * 发送加密数据（应用层调用）
     */
    public void sendEncryptedData(ChannelHandlerContext ctx, byte[] data) {
        if (!handshakeCompleted) {
            throw new IllegalStateException("MSE/PE handshake not completed");
        }

        // 加密数据（RC4 模式）
        byte[] encryptedData;
        if (cryptoMode == MsePeConstants.CRYPTO_RC4) {
            encryptedData = outboundCipher.encrypt(data);
        } else {
            encryptedData = data; // 明文模式直接透传
        }

        // 发送数据
        ctx.writeAndFlush(io.netty.buffer.Unpooled.wrappedBuffer(encryptedData));
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("MSE/PE channel exception: ", cause);
//        log.error("MSE/PE channel exception: " + cause.getMessage());
        ctx.close();
    }
}
