package org.example.db;

public interface DbManagementService {

    default void start() {}

    default void stop() {}
}