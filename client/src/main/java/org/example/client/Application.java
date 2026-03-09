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
    private Network network;
    private AuthController authController;

    @Override
    public void start(Stage primaryStage) throws IOException {
        this.chatStage = primaryStage;
        initAuthView();
        initChatView();
    }

    private void initChatView() throws IOException {
        chatWindowLoader = new FXMLLoader(Application.class.getResource("client-view.fxml"));
        Scene scene = new Scene(chatWindowLoader.load(), 400, 400);
        chatStage.setTitle("Chat Client");
        chatStage.setScene(scene);
        chatStage.setOnCloseRequest((
                WindowEvent event) -> {
            Platform.exit();
            System.exit(0);
        });

        ClientController clientController = chatWindowLoader.getController();
        clientController.setNetwork(network);
    }

    private void initAuthView() throws IOException {
        authStage = new Stage();
        authLoader = new FXMLLoader(Application.class.getResource("auth-view.fxml"));
        AnchorPane authDialogPanel = authLoader.load();

        authController = authLoader.getController();

        network = new Network(
            (args) -> {
                Platform.runLater(() -> {
                    ClientController cc = chatWindowLoader.getController();
                    cc.appendMessage((String) args[0]);
                });
            },
            (args) -> {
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
