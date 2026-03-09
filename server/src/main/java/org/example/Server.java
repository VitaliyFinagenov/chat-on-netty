package org.example;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.example.db.DbManagementService;
import org.example.db.impl.DbManagementServiceImpl;

public class Server {

    private static final Logger LOGGER = LogManager.getLogger(Server.class);
    private static DbManagementService dbManagementService = new DbManagementServiceImpl();
    static DbManagementService dbService;

    public void start(int port) {
        EventLoopGroup bossGroup = new NioEventLoopGroup(1);
        EventLoopGroup workerGroup = new NioEventLoopGroup();
        LOGGER.info("Запуск Server...");
        try {
            ServerBootstrap b = new ServerBootstrap();
            dbManagementService.start();
            dbService = dbManagementService;
            b.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel socketChannel) {
                            socketChannel.pipeline().addLast(new StringDecoder(), new StringEncoder(), new ServerHandler());
                        }
                    });
            ChannelFuture future = b.bind(port).sync();
            LOGGER.info("Сервер успешно привязан к порту {}", port);
            future.channel().closeFuture().sync();
        } catch (Exception e) {
            LOGGER.error("Ошибка: {}", e.getMessage());
        } finally {
            bossGroup.shutdownGracefully();
            workerGroup.shutdownGracefully();
            dbManagementService.stop();
            LOGGER.info("Сервер остановлен");
        }
    }
}
