package org.example;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ServerHandler extends SimpleChannelInboundHandler<String> {
    private static final Logger LOGGER = LogManager.getLogger(ServerHandler.class);
    private static final List<Channel> CHANNELS = new ArrayList<>();
    private static final Map<Channel, String> AUTHENTICATED_USERS = new ConcurrentHashMap<>();
    private static int clientIndex = 1;
    private String clientName;

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        clientName = "Клиент №" + clientIndex;
        LOGGER.info("Клиент {} подключился {}", clientName, ctx.channel().remoteAddress());
        CHANNELS.add(ctx.channel());
        clientIndex++;
        ctx.writeAndFlush("Подключение установлено. Введите /AUTH login password для авторизации.\n");
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, String s){
        LOGGER.info("Получено сообщение от {}: {}", clientName, s);

        if (s.startsWith("/AUTH ")) {
            String[] parts = s.substring(6).split(" ", 2);
            if (parts.length == 2) {
                String login = parts[0];
                String password = parts[1];

                String username = Server.dbService.authenticate(login, password);

                if (username != null) {
                    AUTHENTICATED_USERS.put(ctx.channel(), username);
                    clientName = username;
                    ctx.writeAndFlush("AUTH_SUCCESS " + username);
                    LOGGER.info("Пользователь {} авторизовался как {}", login, username);
                } else {
                    ctx.writeAndFlush("AUTH_ERROR Неверный логин или пароль");
                    LOGGER.warn("Неудачная попытка авторизации: {}", login);
                }
            } else {
                ctx.writeAndFlush("AUTH_ERROR Неверный формат команды. Используйте: /AUTH login password");
            }
            return;
        }

        String authenticatedName = AUTHENTICATED_USERS.get(ctx.channel());
        if (authenticatedName == null) {
            ctx.writeAndFlush("AUTH_ERROR Сначала авторизуйтесь с помощью /AUTH login password");
            return;
        }

        if (s.startsWith("/RENAME ")) {
            String newNickName = s.split("\\s", 2)[1];
            AUTHENTICATED_USERS.put(ctx.channel(), newNickName);
            broadCastMessage("SERVER", "Пользователь " + authenticatedName + " поменял имя на " + newNickName);
            return;
        }

        broadCastMessage(authenticatedName, s);
    }

    public void broadCastMessage(String clientName, String message) {
        String outMessage = String.format("[%s]: %s\n", clientName, message);
        for (Channel channel : CHANNELS) {
            channel.writeAndFlush(outMessage);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        LOGGER.error("Ошибка: {}", cause.getMessage());
        String name = AUTHENTICATED_USERS.remove(ctx.channel());
        if (name != null) {
            broadCastMessage("SERVER", "Пользователь " + name + " отключился.");
        }
        CHANNELS.remove(ctx.channel());
        ctx.close();
    }

    @Override
    public void channelUnregistered(ChannelHandlerContext ctx) throws Exception {
        super.channelUnregistered(ctx);
        String name = AUTHENTICATED_USERS.remove(ctx.channel());
        if (name != null) {
            broadCastMessage("SERVER", "Пользователь " + name + " вышел из сети.");
        }
        CHANNELS.remove(ctx.channel());
        ctx.close();
    }
}
