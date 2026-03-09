package org.example.client;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;

public class ClientHandler extends SimpleChannelInboundHandler<String> {
    private final Callback onMessageReceivedCCallback;

    public ClientHandler(Callback onMessageReceivedCCallback) {
        this.onMessageReceivedCCallback = onMessageReceivedCCallback;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext channelHandlerContext, String s) {
        if (onMessageReceivedCCallback != null) {
            onMessageReceivedCCallback.callback(s);//добавляет историю чата текущей сессии
        }
    }
}