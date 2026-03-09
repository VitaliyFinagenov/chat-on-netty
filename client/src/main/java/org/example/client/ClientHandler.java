package org.example.client;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;

public class ClientHandler extends SimpleChannelInboundHandler<String> {
    private final Callback onMessageReceivedCallback;
    private final Callback onAuthCallback;

    public ClientHandler(Callback onMessageReceivedCallback, Callback onAuthCallback) {
        this.onMessageReceivedCallback = onMessageReceivedCallback;
        this.onAuthCallback = onAuthCallback;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, String s) {
        if (s.startsWith("AUTH_SUCCESS ")) {
            String username = s.substring(13);
            if (onAuthCallback != null) {
                onAuthCallback.callback("AUTH_SUCCESS", username);
            }
        } else if (s.startsWith("AUTH_ERROR ")) {
            String error = s.substring(11);
            if (onAuthCallback != null) {
                onAuthCallback.callback("AUTH_ERROR", error);
            }
        } else if (onMessageReceivedCallback != null) {
            onMessageReceivedCallback.callback(s);
        }
    }
}