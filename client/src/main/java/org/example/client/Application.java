package org.example.client;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.layout.AnchorPane;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import java.io.IOException;

public class Application extends javafx.application.Application {
    private Stage chatStage;
    private Stage authStage;
    private FXMLLoader chatWindowLoader;
    private FXMLLoader authLoader;

    @Override
    public void start(Stage primaryStage) throws IOException {
        this.chatStage = primaryStage;
        initChatView();
        initAuthView();
    }

    private void initChatView() throws IOException {
        chatWindowLoader = new FXMLLoader(Application.class.getResource("client-view.fxml"));
        Scene scene = new Scene(chatWindowLoader.load(), 400, 400); // fxmlLoader.load() типа вместо Parent root
        chatStage.setTitle("Chat Client");
        chatStage.setScene(scene);
        chatStage.setOnCloseRequest((
                WindowEvent event) -> {
            Platform.exit();
            System.exit(0);
        });
        chatStage.show();
    }

    private void initAuthView() throws IOException {
        authStage = new Stage();
        authLoader = new FXMLLoader(Application.class.getResource("auth-view.fxml"));
        AnchorPane authDialogPanel = authLoader.load();
        authStage.initOwner(chatStage);
        authStage.initModality(Modality.WINDOW_MODAL);
        authStage.setScene(new Scene(authDialogPanel));
        authStage.show();
    }

//    @Override
//    public void init() {
//        INSTANCE = this;
//    }
//
//    public static void main(String[] args) {
//        launch();
//    }
//
//    public Stage getAuthStage() {
//        return authStage;
//    }
//
//    public Stage getChatStage() {
//        return chatStage;
//    }
//
//    public ClientController getChatController() {
//        return chatWindowLoader.getController();
//    }
//
//    public AuthController getAuthController() {
//        return authLoader.getController();
//    }
//
//    public static ClientChat getInstance() {
//        return INSTANCE;
//    }
}
