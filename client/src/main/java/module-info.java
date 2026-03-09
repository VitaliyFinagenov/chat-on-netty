module org.example.client {
    requires javafx.controls;
    requires javafx.fxml;
    requires io.netty.transport;
    requires io.netty.codec;
    requires org.apache.logging.log4j;


    opens org.example.client to javafx.fxml;
    exports org.example.client;
}