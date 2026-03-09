package org.example.db.impl;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.example.db.DbManagementService;

import java.sql.*;

public class DbManagementServiceImpl implements DbManagementService {

    private static final String DATABASE_URL = "jdbc:postgresql://localhost:5432/postgres";
    private static final String DB_USER = "postgres";
    private static final String DB_PASSWORD = "password";
    private static final Logger LOGGER = LogManager.getLogger(DbManagementServiceImpl.class);
    private PreparedStatement getUsernameStatement;
    private PreparedStatement updateUsernameStatement;

    private Connection connection;


    @Override
    public void start() {
        try {
            LOGGER.info("Идет подключение к базе данных.");
            connection = DriverManager.getConnection(DATABASE_URL, DB_USER, DB_PASSWORD);
            getUsernameStatement = createGetUsernameStatement();
            updateUsernameStatement = createUpdateUsernameStatement();
            healthCheck();
            LOGGER.info("Подключение к базе данных установлено.");
        } catch (SQLException exception) {
            exception.printStackTrace();
            LOGGER.error("Ошибка подключения к базе данных.");
            throw new RuntimeException(String.format("Ошибка работы %s", DbManagementServiceImpl.class.getSimpleName()));
        }
    }

    private void healthCheck() throws SQLException {
        try (PreparedStatement preparedStatement = connection.prepareStatement("SELECT username FROM users WHERE id = ?")) {

            // 1. Сначала установить параметры
            preparedStatement.setInt(1, 1);

            // 2. Потом выполнить запрос
            try (ResultSet resultSet = preparedStatement.executeQuery()) {

                if (resultSet.next()) {
                    LOGGER.info("База данных: данные получены");
                }
            }
        } catch (SQLException exception) {
            LOGGER.error("База данных: данные не получены: {}", exception.getMessage(), exception);
            throw exception;  // Перебрасываем, если нужно
        }
    }

    @Override
    public void stop() {
        try {
            if (getUsernameStatement != null) {
                getUsernameStatement.close();
            }

            if (updateUsernameStatement != null) {
                updateUsernameStatement.close();
            }

            if (connection != null) {
                connection.close();
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
        }
    }

    @Override
    public String authenticate(String login, String password) {
        try {
            getUsernameStatement.setString(1, login);
            getUsernameStatement.setString(2, password);

            try (ResultSet rs = getUsernameStatement.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("username");
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Ошибка аутентификации: {}", e.getMessage());
        }
        return null;
    }

    private PreparedStatement createUpdateUsernameStatement() throws SQLException {
        return connection.prepareStatement("UPDATE users SET username = ? WHERE username = ? ");
    }

    private PreparedStatement createGetUsernameStatement() throws SQLException {
        return connection.prepareStatement("SELECT username FROM users WHERE login = ? AND password = ? ");
    }
}
