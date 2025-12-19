package temp;

import com.torrent4j.encryption.MsePeHandshaker;
import com.torrent4j.netty.handler.MsePeChannelHandler;
import com.torrent4j.utils.ByteUtils;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class MsePeServerExample {
    // 监听端口
    private static final int LISTEN_PORT = 6881;
    // 种子 infoHash（示例值，需替换为实际种子的 infoHash）
    private static byte[] INFO_HASH = new byte[20];

    public static void main(String[] args) throws InterruptedException {
        NioEventLoopGroup bossGroup = new NioEventLoopGroup(1);
        NioEventLoopGroup workerGroup = new NioEventLoopGroup();
        INFO_HASH = ByteUtils.hex2Bytes("e2467cbf021192c241367b892230dc1e05c0580e");

        try {
            ServerBootstrap bootstrap = new ServerBootstrap()
                    .group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            // 添加 MSE/PE 加密处理器（Server 角色）
                            ch.pipeline().addLast(new MsePeChannelHandler(MsePeHandshaker.Role.SERVER, INFO_HASH));
                            // TODO: 添加 BT 协议处理器（如握手、Piece 传输等）
                        }
                    });

            // 绑定端口并启动
            ChannelFuture future = bootstrap.bind(LISTEN_PORT).sync();
            log.info("Server listening on port " + LISTEN_PORT);

            // 等待服务器关闭
            future.channel().closeFuture().sync();
        } finally {
            bossGroup.shutdownGracefully();
            workerGroup.shutdownGracefully();
        }
    }
}
