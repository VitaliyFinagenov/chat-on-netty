package org.example.client;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

import java.net.URL;
import java.util.ResourceBundle;

public class ClientController implements Initializable {
    private Network network;

    @FXML
    TextField msgField; //получение доступа к текстовому полю (по id из файла client-view.fxml)

    @FXML
    TextArea mainArea; //получение доступа к области текста.(по id из файла client-view.fxml)(TextArea вывод исх. и получ. сообщений)

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        network = new Network((args) -> { //в конструкторе в основное поле добавляется текст в котором аргументы (история сообщений)
            mainArea.appendText((String) args[0]);
        });
    }

    public void sendMsgAct(ActionEvent actionEvent) {
        network.sendMessage(msgField.getText());//отправили msg
        msgField.clear();//очистили поле для сообщений
        msgField.requestFocus();//команда чтоб пользователь снова мог писать в это поле
    }

    public void exitAction() {
        network.close();
        Platform.exit();
    }
}
