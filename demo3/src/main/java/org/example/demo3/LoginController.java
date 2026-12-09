package org.example.demo3;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.net.URL;

public class LoginController {

    @FXML private BorderPane rootPane;
    @FXML private ToggleButton btnTabSignIn;
    @FXML private ToggleButton btnTabRegister;
    @FXML private VBox signInPane;
    @FXML private VBox registerPane;
    @FXML private TextField txtLoginUsername;
    @FXML private PasswordField txtLoginPhone;

    @FXML private TextField txtRegUsername;
    @FXML private TextField txtRegFullName;
    @FXML private TextField txtRegPhone;

    @FXML private Label lblFormTitle;
    @FXML private Label lblFormSubtitle;
    @FXML private HBox statusBox;
    @FXML private Label lblAuthStatus;

    private InventoryApp app;
    private DatabaseManager dbManager;

    @FXML
    public void initialize() {
        URL loginCss = getClass().getResource("/org/example/demo3/login.css");
        if (loginCss == null) {
            loginCss = LoginController.class.getResource("login.css");
        }
        if (loginCss != null) {
            rootPane.getStylesheets().add(loginCss.toExternalForm());
        }

        showMode(false);

        rootPane.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null) {
                scene.windowProperty().addListener((o, oldWindow, window) -> maximize(window));
                maximize(scene.getWindow());
            }
        });
    }

    @FXML
    private void handleShowSignIn() {
        showMode(false);
    }

    @FXML
    private void handleShowRegister() {
        showMode(true);
    }

    private void showMode(boolean register) {
        signInPane.setVisible(!register);
        signInPane.setManaged(!register);
        registerPane.setVisible(register);
        registerPane.setManaged(register);
        btnTabSignIn.setSelected(!register);
        btnTabRegister.setSelected(register);
        lblFormTitle.setText(register ? "Create your account" : "Welcome back");
        lblFormSubtitle.setText(register ? "Join in a minute and start shopping" : "Sign in to start shopping");
        statusBox.setVisible(false);
        statusBox.setManaged(false);
    }

    private void maximize(Window window) {
        if (window instanceof Stage stage) {
            Platform.runLater(() -> stage.setMaximized(true));
        }
    }

    public void setAppContext(InventoryApp app, DatabaseManager dbManager) {
        this.app = app;
        this.dbManager = dbManager;
    }

    @FXML
    private void handleLogin() {
        if (dbManager == null || app == null) {
            setStatus("System not initialized.");
            return;
        }

        String username = txtLoginUsername.getText().trim();
        String phone = txtLoginPhone.getText().trim();

        if (username.isEmpty() || phone.isEmpty()) {
            setStatus("Please enter both username and phone number.");
            return;
        }

        User user = dbManager.findUser(username, phone);
        if (user == null) {
            if (!dbManager.usernameExists(username)) {
                setStatus("Username not found. Switch to 'Register (First Time)' to create an account.");
            } else {
                setStatus("Phone number does not match this username.");
            }
            return;
        }

        if (user.isOwner()) {
            app.showOwnerView(user);
        } else {
            app.showCustomerView(user);
        }
    }

    @FXML
    private void handleRegister() {
        if (dbManager == null || app == null) {
            setStatus("System not initialized.");
            return;
        }

        String username = txtRegUsername.getText().trim();
        String fullName = txtRegFullName.getText().trim();
        String phone = txtRegPhone.getText().trim();

        if (username.isEmpty() || fullName.isEmpty() || phone.isEmpty()) {
            setStatus("Please fill in username, full name, and phone number.");
            return;
        }

        if (dbManager.usernameExists(username)) {
            setStatus("This username is already taken. Try another one or sign in.");
            return;
        }

        boolean created = dbManager.registerUser(username, fullName, phone);
        if (!created) {
            setStatus("Could not register user. Check database connection.");
            return;
        }

        User newUser = dbManager.findUser(username, phone);
        if (newUser != null) {
            app.showCustomerView(newUser);
        } else {
            app.showCustomerView(new User(username, fullName, phone, "CUSTOMER"));
        }
    }

    private void setStatus(String message) {
        lblAuthStatus.setText(message);
        statusBox.setVisible(true);
        statusBox.setManaged(true);
    }
}
