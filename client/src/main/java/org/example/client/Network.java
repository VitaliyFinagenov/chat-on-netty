package org.example.client;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class Network {
    private SocketChannel channel;
    private Callback onMessageReceivedCallback;
    private Callback onAuthCallback;

    private static final String HOST = "localhost";
    private static final int PORT = 9090;
    private static final Logger LOGGER = LogManager.getLogger(Network.class);

    public Network(Callback onMessageReceivedCallback, Callback onAuthCallback) {
        this.onMessageReceivedCallback = onMessageReceivedCallback;
        this.onAuthCallback = onAuthCallback;
        Thread thread = new Thread(() -> {
            EventLoopGroup workerGroup = new NioEventLoopGroup();
            try {
                Bootstrap bootstrap = new Bootstrap();
                bootstrap.group(workerGroup)
                        .channel(NioSocketChannel.class)
                        .handler(new ChannelInitializer<SocketChannel>() {
                            @Override
                            protected void initChannel(SocketChannel socketChannel) throws Exception {
                                channel = socketChannel;
                                socketChannel.pipeline().addLast(new StringDecoder(), new StringEncoder(), new ClientHandler(onMessageReceivedCallback, onAuthCallback));
                            }
                        });
                ChannelFuture future = bootstrap.connect(HOST, PORT).sync();
                future.channel().closeFuture().sync();
            } catch (Exception exception) {
                LOGGER.error("Ошибка: {}", exception.getMessage());
            } finally {
                workerGroup.shutdownGracefully();
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    public void sendMessage(String str) {
        channel.writeAndFlush(str);
    }

    public void sendAuth(String login, String password) {
        channel.writeAndFlush("/AUTH " + login + " " + password);
    }

    public void close() {
        channel.close();
    }
}
