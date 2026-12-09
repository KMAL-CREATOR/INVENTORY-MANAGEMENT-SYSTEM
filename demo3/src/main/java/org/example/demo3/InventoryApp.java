package org.example.demo3;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;

public class InventoryApp extends Application {

    private Stage primaryStage;
    private DatabaseManager dbManager;
    private InventoryManager inventoryManager;

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        this.dbManager = new DatabaseManager();
        this.inventoryManager = new InventoryManager(this.dbManager);

        primaryStage.setMinWidth(1000);
        primaryStage.setMinHeight(650);

        showLoginView();
        primaryStage.show();
    }

    public void showLoginView() {
        try {
            FXMLLoader loader = createLoader("/org/example/demo3/login-view.fxml");
            Parent root = loader.load();
            LoginController controller = loader.getController();
            controller.setAppContext(this, dbManager);
            setSceneRoot(root, "Inventory System - Login");
        } catch (IOException e) {
            System.out.println("Failed to load login view: " + e.getMessage());
        }
    }

    public void showOwnerView(User currentUser) {
        try {
            FXMLLoader loader = createLoader("/org/example/demo3/owner-view.fxml");
            Parent root = loader.load();
            OwnerController controller = loader.getController();
            controller.setAppContext(this, inventoryManager, dbManager, currentUser);
            setSceneRoot(root, "Inventory System - Owner Portal (" + currentUser.getUsername() + ")");
        } catch (IOException e) {
            System.out.println("Failed to load owner view: " + e.getMessage());
        }
    }

    public void showCustomerView(User currentUser) {
        try {
            FXMLLoader loader = createLoader("/org/example/demo3/customer-view.fxml");
            Parent root = loader.load();
            CustomerController controller = loader.getController();
            controller.setAppContext(this, inventoryManager, dbManager, currentUser);
            setSceneRoot(root, "Inventory System - Customer Store (" + currentUser.getUsername() + ")");
        } catch (IOException e) {
            System.out.println("Failed to load customer view: " + e.getMessage());
        }
    }

    private FXMLLoader createLoader(String resourcePath) {
        URL location = getClass().getResource(resourcePath);
        if (location == null) {
            throw new IllegalStateException("FXML resource not found: " + resourcePath);
        }
        return new FXMLLoader(location);
    }

    private void setSceneRoot(Parent root, String title) {
        Scene scene = primaryStage.getScene();
        if (scene == null) {
            Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
            scene = new Scene(root, bounds.getWidth(), bounds.getHeight());
            URL css = getClass().getResource("/org/example/demo3/style.css");
            if (css != null) {
                scene.getStylesheets().add(css.toExternalForm());
            }
            primaryStage.setX(bounds.getMinX());
            primaryStage.setY(bounds.getMinY());
            primaryStage.setWidth(bounds.getWidth());
            primaryStage.setHeight(bounds.getHeight());
            primaryStage.setScene(scene);
        } else {
            scene.setRoot(root);
        }
        primaryStage.setMaximized(true);
        primaryStage.setTitle(title);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
