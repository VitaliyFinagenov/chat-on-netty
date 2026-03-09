package org.example;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;

public class ServerHandler extends SimpleChannelInboundHandler<String> {
    private static final Logger LOGGER = LogManager.getLogger(ServerHandler.class);
    private static final List<Channel> CHANNELS = new ArrayList<>();
    private static int clientIndex = 1;
    private String clientName;

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        clientName = "Клиент №" + clientIndex;
        LOGGER.info("Клиент {} подключился {}", clientName, ctx.channel().remoteAddress());
        CHANNELS.add(ctx.channel());
        clientIndex++;
        broadCastMessage("SERVER", "Подключился новый клиент - " + clientName);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext channelHandlerContext, String s){
        LOGGER.info("Получено сообщение от {}: {}",clientName, s);
        if (s.startsWith("/")) {//если клиент пишет "/...", то это команда
            if (s.startsWith("/RENAME ")) {//если "/RENAME ...", то смена имени
                String newNickName = s.split("\\s", 2)[1];//делим по пробелу на 2 части
                LOGGER.info("Клиент {} сменил имя на {}", clientName, newNickName);
                broadCastMessage("SERVER", "Клиент " + clientName + " поменял имя на " + newNickName);
                clientName = newNickName;
            }
            return;
        }
        broadCastMessage(clientName, s);
    }

    public void broadCastMessage(String clientName, String message) {//сообщение всем пользователям
        String outMessage = String.format("[%s]: %s\n", clientName, message);
        for (Channel channel : CHANNELS) {//пройтись по листу пользователей и каждому отправить сообщение
            channel.writeAndFlush(outMessage);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        LOGGER.error("{} отключился.", clientName);
        CHANNELS.remove(ctx.channel());
        broadCastMessage("SERVER", "Клиент " + clientName + " вышел из сети.");
        ctx.close();
    }

    @Override
    public void channelUnregistered(ChannelHandlerContext ctx) throws Exception {
        super.channelUnregistered(ctx);
        CHANNELS.remove(ctx.channel());
        broadCastMessage("SERVER", "Клиент " + clientName + " вышел из сети.");
        ctx.close();
    }
}
