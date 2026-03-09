package org.example;

public class ServerMain {

    private static final int PORT = 9090;

    public static void main(String[] args) {
        new Server().start(PORT);
    }
}