package org.example.db;

public interface DbManagementService {

    default void start() {}

    default void stop() {}

    default String authenticate(String login, String password) {
        return null;
    }
}