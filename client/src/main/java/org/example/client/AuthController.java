package org.example.client;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import java.util.function.Consumer;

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
