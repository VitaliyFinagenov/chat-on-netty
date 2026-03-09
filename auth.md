# Реализация авторизации пользователя

## Обзор текущего состояния

В проекте уже есть:
- Подключение к PostgreSQL в `DbManagementServiceImpl`
- Метод `createGetUsernameStatement()` для проверки логина/пароля
- UI: `auth-view.fxml` с полями login, password и кнопка authButton
- Пустой метод `executeAuth()` в `AuthController`
- `Network.java` для отправки сообщений на сервер
- `ServerHandler` для обработки сообщений на сервере

## Схема работы

```
Клиент                          Сервер
   |                              |
   |-- /AUTH login password ----->|
   |                              |-- Проверка в БД
   |<---- AUTH_SUCCESS username --|
   |                              |
   |<---- AUTH_ERROR message ------|
```

---

## Шаг 1: SQL скрипт для создания таблицы users

Создай таблицу users в PostgreSQL:

```sql
CREATE TABLE IF NOT EXISTS users (
    id SERIAL PRIMARY KEY,
    login VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(255) NOT NULL,
    username VARCHAR(50) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Тестовый пользователь (пароль: password123)
INSERT INTO users (login, password, username) 
VALUES ('user1', 'password123', 'User One')
ON CONFLICT (login) DO NOTHING;
```

---

## Шаг 2: Расширение DbManagementService

### 2.1. Интерфейс `DbManagementService.java`

Добавь метод для аутентификации:

```java
package org.example.db;

public interface DbManagementService {

    default void start() {}

    default void stop() {}

    default String authenticate(String login, String password) {
        return null;
    }
}
```

### 2.2. Реализация `DbManagementServiceImpl.java`

Измени метод `createGetUsernameStatement()` и добавь `authenticate()`:

```java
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
```

---

## Шаг 3: Модификация ServerHandler

### 3.1. Хранение авторизованных пользователей

Добавь мапу для хранения авторизованных каналов:

```java
public class ServerHandler extends SimpleChannelInboundHandler<String> {
    private static final Map<Channel, String> AUTHENTICATED_USERS = new ConcurrentHashMap<>();
    private String clientName;
    // ... остальной код
}
```

### 3.2. Обработка команды /AUTH

Измени метод `channelRead0()`:

```java
@Override
protected void channelRead0(ChannelHandlerContext ctx, String s) {
    LOGGER.info("Получено сообщение от {}: {}", clientName, s);
    
    if (s.startsWith("/AUTH ")) {
        String[] parts = s.substring(6).split(" ", 2);
        if (parts.length == 2) {
            String login = parts[0];
            String password = parts[1];
            
            DbManagementService db = Server.dbService;
            String username = db.authenticate(login, password);
            
            if (username != null) {
                AUTHENTICATED_USERS.put(ctx.channel(), username);
                ctx.writeAndFlush("AUTH_SUCCESS " + username);
                LOGGER.info("Пользователь {} авторизовался как {}", login, username);
            } else {
                ctx.writeAndFlush("AUTH_ERROR Неверный логин или пароль");
                LOGGER.warn("Неудачная попытка авторизации: {}", login);
            }
        } else {
            ctx.writeAndFlush("AUTH_ERROR Неверный формат команды");
        }
        return;
    }
    
    // Проверка авторизации для обычных сообщений
    String authenticatedName = AUTHENTICATED_USERS.get(ctx.channel());
    if (authenticatedName == null) {
        ctx.writeAndFlush("AUTH_ERROR Сначала авторизуйтесь");
        return;
    }
    
    // Обработка команд и сообщений
    if (s.startsWith("/RENAME ")) {
        String newNickName = s.split("\\s", 2)[1];
        AUTHENTICATED_USERS.put(ctx.channel(), newNickName);
        broadCastMessage("SERVER", "Пользователь " + authenticatedName + " поменял имя на " + newNickName);
        return;
    }
    
    broadCastMessage(authenticatedName, s);
}
```

### 3.3. Очистка при отключении

```java
@Override
public void channelUnregistered(ChannelHandlerContext ctx) throws Exception {
    super.channelUnregistered(ctx);
    String name = AUTHENTICATED_USERS.remove(ctx.channel());
    if (name != null) {
        broadCastMessage("SERVER", "Пользователь " + name + " вышел из сети.");
    }
    ctx.close();
}

@Override
public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
    LOGGER.error("Ошибка: {}", cause.getMessage());
    AUTHENTICATED_USERS.remove(ctx.channel());
    ctx.close();
}
```

---

## Шаг 4: Расширение Server

Сделай `dbService` доступным:

```java
public class Server {
    static DbManagementService dbService;
    
    public void start(int port) {
        // ...
        dbService = dbManagementService;
        // ...
    }
}
```

---

## Шаг 5: Расширение Network

Добавь метод для отправки авторизации и callback для результата:

```java
public class Network {
    private SocketChannel channel;
    private Callback authCallback;
    
    public Network(Callback onMessageReceivedCCallback, Callback authCallback) {
        this.authCallback = authCallback;
        // ... остальной код инициализации
    }
    
    public void sendAuth(String login, String password) {
        channel.writeAndFlush("/AUTH " + login + " " + password);
    }
    
    // ... остальные методы
}
```

---

## Шаг 6: Модификация ClientHandler

Обработка ответа авторизации:

```java
@Override
protected void channelRead0(ChannelHandlerContext ctx, String s) {
    if (s.startsWith("AUTH_SUCCESS ")) {
        String username = s.substring(13);
        if (authCallback != null) {
            authCallback.callback("AUTH_SUCCESS", username);
        }
    } else if (s.startsWith("AUTH_ERROR ")) {
        String error = s.substring(11);
        if (authCallback != null) {
            authCallback.callback("AUTH_ERROR", error);
        }
    } else if (onMessageReceivedCCallback != null) {
        onMessageReceivedCCallback.callback(s);
    }
}
```

---

## Шаг 7: Реализация AuthController

```java
public class AuthController {
    
    @FXML
    TextField login;
    
    @FXML
    PasswordField password;
    
    @FXML
    public Button authButton;
    
    private Network network;
    private Consumer<Boolean> onAuthResult;
    
    public void setNetwork(Network network) {
        this.network = network;
    }
    
    public void setOnAuthResult(Consumer<Boolean> callback) {
        this.onAuthResult = callback;
    }
    
    public void executeAuth(ActionEvent actionEvent) {
        String loginText = login.getText().trim();
        String passwordText = password.getText();
        
        if (loginText.isEmpty() || passwordText.isEmpty()) {
            showError("Заполните все поля");
            return;
        }
        
        authButton.setDisable(true);
        network.sendAuth(loginText, passwordText);
    }
    
    public void handleAuthResult(String result, String data) {
        authButton.setDisable(false);
        
        if ("AUTH_SUCCESS".equals(result)) {
            if (onAuthResult != null) {
                onAuthResult.accept(true);
            }
        } else {
            showError(data);
            if (onAuthResult != null) {
                onAuthResult.accept(false);
            }
        }
    }
    
    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Ошибка авторизации");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
```

---

## Шаг 8: Модификация Application

Свяжи AuthController с Network:

```java
public class Application extends javafx.application.Application {
    private Network network;
    private AuthController authController;
    
    @Override
    public void start(Stage primaryStage) throws IOException {
        this.chatStage = primaryStage;
        initAuthView();  // Сначала инициализируем auth
        initChatView();
    }
    
    private void initChatView() throws IOException {
        // ... существующий код
    }
    
    private void initAuthView() throws IOException {
        authStage = new Stage();
        authLoader = new FXMLLoader(Application.class.getResource("auth-view.fxml"));
        AnchorPane authDialogPanel = authLoader.load();
        
        authController = authLoader.getController();
        
        // Создаем Network с callback для авторизации
        network = new Network(
            (args) -> {
                // callback для сообщений чата
                Platform.runLater(() -> {
                    ClientController cc = chatWindowLoader.getController();
                    cc.appendMessage((String) args[0]);
                });
            },
            (args) -> {
                // callback для авторизации
                Platform.runLater(() -> {
                    authController.handleAuthResult((String) args[0], (String) args[1]);
                });
            }
        );
        
        authController.setNetwork(network);
        authController.setOnAuthResult((success) -> {
            if (success) {
                authStage.close();
                chatStage.show();
            }
        });
        
        authStage.initOwner(chatStage);
        authStage.initModality(Modality.WINDOW_MODAL);
        authStage.setScene(new Scene(authDialogPanel));
        authStage.show();
    }
}
```

---

## Шаг 9: Обновление ClientController

Добавь метод для добавления сообщений:

```java
public class ClientController implements Initializable {
    
    public void appendMessage(String message) {
        mainArea.appendText(message);
    }
    
    // ... остальной код
}
```

---

## Итоговый протокол авторизации

| Клиент → Сервер | Описание |
|-----------------|----------|
| `/AUTH login password` | Запрос авторизации |

| Сервер → Клиент | Описание |
|-----------------|----------|
| `AUTH_SUCCESS username` | Успешная авторизация |
| `AUTH_ERROR message` | Ошибка авторизации |

---

## Запуск и тестирование

1. Создай таблицу users в PostgreSQL
2. Запусти сервер: `mvn -pl server compile exec:java`
3. Запусти клиент: `mvn -pl client compile exec:java`
4. Введи логин `user1` и пароль `password123`

---

## Опциональные улучшения

1. **Хеширование паролей** - используй BCrypt или Argon2
2. **JWT токены** - для поддержки переподключения
3. **Валидация** - проверка длины логина/пароля
4. **Обработка регистрации** - добавь `/REGISTER login password username`
