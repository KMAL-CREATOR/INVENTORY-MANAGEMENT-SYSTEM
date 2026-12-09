module org.example.demo3 {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.sql;
    requires mysql.connector.j;
    requires java.prefs;

    opens org.example.demo3 to javafx.fxml, javafx.base;
    exports org.example.demo3;
}