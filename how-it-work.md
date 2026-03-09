# Как работает авторизация в чате

## Обзор архитектуры

Приложение состоит из двух частей:
- **Сервер** (Netty) — принимает сообщения, хранит пользователей, рассылает сообщения
- **Клиент** (JavaFX) — UI для отправки/приёма сообщений, форма авторизации

До изменений чат работал без авторизации — любой мог подключиться и писать от любого имени.

Цель: добавить аутентификацию через PostgreSQL базу данных.

---

## Схема работы авторизации

```
Клиент                                    Сервер
  |                                         |
  |-------- /AUTH login password ---------->|
  |                                         |--- authenticate() ---> PostgreSQL
  |                                         |<-- username / null ----|
  |<------- AUTH_SUCCESS username ----------|
  |   (или AUTH_ERROR сообщение)            |
  |                                         |
  |-------- Привет! ----------------------->| (теперь доступно)
  |                                         |
  |<------- [User]: Привет! ---------------| ( broadcast)
```

Протокол общения:
- `Клиент → Сервер`: `/AUTH login password`
- `Сервер → Клиент`: `AUTH_SUCCESS username` или `AUTH_ERROR сообщение`

---

## Изменения по шагам

### Шаг 1: База данных

**Где:** PostgreSQL

**Что добавлено:** Таблица users с полями login, password, username

```sql
CREATE TABLE users (
    id SERIAL PRIMARY KEY,
    login VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(255) NOT NULL,
    username VARCHAR(50) NOT NULL
);
```

**Почему:** Нужно откуда-то получать данные для проверки логина и пароля.

---

### Шаг 2: Интерфейс DbManagementService

**Где:** `server/src/main/java/org/example/db/DbManagementService.java`

**Что добавлено:**
```java
default String authenticate(String login, String password) {
    return null;
}
```

**Почему:** Интерфейс определяет контракт. Метод `authenticate()` будет реализован в классе-реализации.

---

### Шаг 3: Реализация DbManagementServiceImpl

**Где:** `server/src/main/java/org/example/db/impl/DbManagementServiceImpl.java`

**Что добавлено:**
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

**Как работает:**
1. Подставляет login и password в SQL-запрос (подготовленный statement)
2. Выполняет запрос: `SELECT username FROM users WHERE login = ? AND password = ?`
3. Если найдена строка — возвращает username
4. Если нет — возвращает null

**Почему так:**
- PreparedStatement защищает от SQL-инъекций
- Используется try-with-resources для автоматического закрытия ResultSet

---

### Шаг 4: Server — статический доступ к DbService

**Где:** `server/src/main/java/org/example/Server.java`

**Что добавлено:**
```java
static DbManagementService dbService;
```

В методе `start()`:
```java
dbManagementService.start();
dbService = dbManagementService;
```

**Зачем:** ServerHandler не имеет прямого доступа к DbManagementService. Сделали статическое поле `dbService`, чтобы Handler мог вызвать `Server.dbService.authenticate()`.

**Почему статическое:** Каждый новый клиент создаёт новый ServerHandler. Статическое поле позволяет всем Handler-ам обращаться к одному и тому же экземпляру БД.

---

### Шаг 5: ServerHandler — логика авторизации

**Где:** `server/src/main/java/org/example/ServerHandler.java`

**Что добавлено:**

1. **Хранилище авторизованных пользователей:**
```java
private static final Map<Channel, String> AUTHENTICATED_USERS = new ConcurrentHashMap<>();
```

2. **Обработка команды /AUTH:**
```java
if (s.startsWith("/AUTH ")) {
    String[] parts = s.substring(6).split(" ", 2);
    if (parts.length == 2) {
        String login = parts[0];
        String password = parts[1];
        String username = Server.dbService.authenticate(login, password);
        
        if (username != null) {
            AUTHENTICATED_USERS.put(ctx.channel(), username);
            ctx.writeAndFlush("AUTH_SUCCESS " + username);
        } else {
            ctx.writeAndFlush("AUTH_ERROR Неверный логин или пароль");
        }
    }
    return;
}
```

3. **Проверка авторизации для обычных сообщений:**
```java
String authenticatedName = AUTHENTICATED_USERS.get(ctx.channel());
if (authenticatedName == null) {
    ctx.writeAndFlush("AUTH_ERROR Сначала авторизуйтесь");
    return;
}
```

4. **Удаление при отключении:**
```java
String name = AUTHENTICATED_USERS.remove(ctx.channel());
```

**Как работает:**
- При подключении пользователь видит приглашение авторизоваться
- Без авторизации может только отправлять команды `/AUTH`
- После успешной авторизации канал связывается с username
- При отправке обычных сообщений берётся username из мапы

**Почему ConcurrentHashMap:** Несколько клиентов могут подключаться одновременно. ConcurrentHashMap потокобезопасен.

---

### Шаг 6: Network — два callback

**Где:** `client/src/main/java/org/example/client/Network.java`

**Что изменено:**
```java
private Callback onMessageReceivedCallback;
private Callback onAuthCallback;

public Network(Callback onMessageReceivedCallback, Callback onAuthCallback) {
    this.onMessageReceivedCallback = onMessageReceivedCallback;
    this.onAuthCallback = onAuthCallback;
    // ...
}
```

Добавлен метод:
```java
public void sendAuth(String login, String password) {
    channel.writeAndFlush("/AUTH " + login + " " + password);
}
```

**Зачем:** Нужно обрабатывать два типа ответа от сервера:
1. Обычные сообщения чата
2. Результат авторизации (успех/ошибка)

**Почему два callback:** Разные события требуют разной обработки. AuthResult закрывает окно и показывает чат, MessageResult добавляет текст в историю.

---

### Шаг 7: ClientHandler — маршрутизация сообщений

**Где:** `client/src/main/java/org/example/client/ClientHandler.java`

**Что добавлено:**
```java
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
```

**Как работает:**
- Сервер отправляет строки, начинающиеся с `AUTH_SUCCESS` или `AUTH_ERROR`
- ClientHandler проверяет префикс и вызывает нужный callback
- Обычные сообщения идут в чат

---

### Шаг 8: AuthController — UI авторизации

**Где:** `client/src/main/java/org/example/client/AuthController.java`

**Что добавлено:**
```java
private Network network;
private Consumer<Boolean> onAuthResult;

public void setNetwork(Network network) { ... }
public void setOnAuthResult(Consumer<Boolean> callback) { ... }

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
        onAuthResult.accept(true);
    } else {
        showError(data);
        onAuthResult.accept(false);
    }
}
```

**Как работает:**
1. Пользователь нажимает "Войти"
2. Валидация полей
3. Отправка `/AUTH login password` на сервер
4. Кнопка блокируется (чтобы не отправлять повторно)
5. При ответе от сервера:
   - Успех → callback(true) → закрытие окна, показ чата
   - Ошибка → показать Alert с текстом ошибки

---

### Шаг 9: ClientController — управление сетью

**Что изменено:** Убрали создание Network из `initialize()`. Добавлены методы:

```java
public void setNetwork(Network network) {
    this.network = network;
}

public void appendMessage(String message) {
    mainArea.appendText(message);
}
```

**Почему:** Network создаётся в Application (чтобы был один инстанс на всё приложение), а не в каждом контролёре отдельно.

---

### Шаг 10: Application — инициализация и связывание

**Где:** `client/src/main/java/org/example/client/Application.java`

**Что изменено:**
```java
@Override
public void start(Stage primaryStage) throws IOException {
    this.chatStage = primaryStage;
    initAuthView();   // Сначала auth
    initChatView();   // Потом chat
}
```

В `initAuthView()`:
```java
network = new Network(
    (args) -> { /* callback для сообщений */ },
    (args) -> { /* callback для авторизации */ }
);

authController.setNetwork(network);
authController.setOnAuthResult((success) -> {
    if (success) {
        authStage.close();
        chatStage.show();
    }
});
```

**Как работает:**
1. Создаётся Network с двумя callback
2. AuthController получает Network для отправки `/AUTH`
3. При успешной авторизации:
   - Окно авторизации закрывается
   - Окно чата показывается
   - ClientController получает Network для отправки сообщений

---

## Поток выполнения

### 1. Запуск приложения
```
Application.start()
  → initAuthView() - создаёт Network, показывает окно авторизации
  → initChatView() - создаёт сцену чата (скрыта)
```

### 2. Авторизация
```
Пользователь вводит логин/пароль
  → AuthController.executeAuth()
  → Network.sendAuth()
  → Netty отправляет "/AUTH login password"
  
Сервер принимает
  → ServerHandler.channelRead0()
  → Server.dbService.authenticate() → PostgreSQL
  → Возвращает username или null
  → ServerHandler отправляет "AUTH_SUCCESS username" или "AUTH_ERROR ..."

ClientHandler принимает
  → Определяет тип сообщения
  → Вызывает authCallback

AuthController.handleAuthResult()
  → Если успех: authStage.close(), chatStage.show()
  → Если ошибка: Alert с текстом
```

### 3. Отправка сообщений
```
Пользователь вводит сообщение
  → ClientController.sendMsgAct()
  → Network.sendMessage()
  
Сервер принимает
  → Проверяет AUTHENTICATED_USERS
  → broadCastMessage() всем подключённым

Все клиенты получают
  → ClientHandler → messageCallback → mainArea.appendText()
```

---

## Ключевые решения

### Почему два окна (auth + chat), а не одно?

JavaFX Stage может быть модальным. Auth — модальное окно (блокирует взаимодействие с другими). Chat — основное.

### Почему статический dbService в Server?

Альтернативы:
1. Передавать DbService в конструктор ServerHandler — но Netty создаёт Handler через рефлексию
2. Использовать Context.withAttribute — сложнее

Статическое поле — проще и эффективно для этого случая.

### Почему ConcurrentHashMap?

Сервер обрабатывает много клиентов параллельно. Обычный HashMap не потокобезопасен. synchronized HashMap медленный. ConcurrentHashMap — оптимально.

### Почему пароли хранятся как есть?

Это учебный пример. В продакшене:
- Хешировать пароли (BCrypt, Argon2)
- Использовать соли
- HTTPS для передачи

---

## Возможные улучшения

1. **Регистрация** — `/REGISTER login password username`
2. **Смена пароля** — безопасная процедура
3. **Токены** — JWT для переподключения без повторного ввода
4. **Список пользователей** — показать кто онлайн
5. **Личные сообщения** — `/MSG username text`
