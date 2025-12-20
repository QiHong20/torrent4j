package temp;

import com.torrent4j.encryption.MsePeHandshaker;
import com.torrent4j.netty.handler.MsePeChannelHandler;
import com.torrent4j.utils.ByteUtils;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class MsePeClientExample {
    // 目标 Peer 地址和端口
//    private static final String PEER_HOST = "192.168.2.62";
    private static final String PEER_HOST = "192.168.3.32";
    //    private static final String PEER_HOST = "127.0.0.1";
    private static final int PEER_PORT = 12560;
    //    private static final int PEER_PORT = 51413;
//    private static final int PEER_PORT = 6881;
    // 种子 infoHash（示例值，需替换为实际种子的 infoHash）
    private static byte[] INFO_HASH = new byte[20];

    public static void main(String[] args) throws InterruptedException {
        INFO_HASH = ByteUtils.hex2Bytes("e2467cbf021192c241367b892230dc1e05c0580e");

        NioEventLoopGroup workerGroup = new NioEventLoopGroup();

        try {
            Bootstrap bootstrap = new Bootstrap()
                    .group(workerGroup)
                    .channel(NioSocketChannel.class)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            // 添加 MSE/PE 加密处理器（Client 角色）
                            ch.pipeline().addLast(new MsePeChannelHandler(MsePeHandshaker.Role.CLIENT, INFO_HASH));
                            // TODO: 添加 BT 协议处理器（如握手、Piece 传输等）
                        }
                    });

            // 连接目标 Peer
            ChannelFuture future = bootstrap.connect(PEER_HOST, PEER_PORT).sync();
            log.info("Client connected to " + PEER_HOST + ":" + PEER_PORT);

            // 等待通道关闭
            future.channel().closeFuture().sync();
        } finally {
            workerGroup.shutdownGracefully();
        }
    }
}
