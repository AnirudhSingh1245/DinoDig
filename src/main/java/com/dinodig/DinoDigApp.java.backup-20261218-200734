
package com.dinodig;

import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

public class DinoDigApp extends Application {

    @Override
    public void start(Stage stage) {

        Label title = new Label("DinoDig");
        title.setStyle(
                "-fx-font-size: 36px;" +
                "-fx-font-weight: bold;" +
                "-fx-text-fill: #E8F0E8;"
        );

        Label subtitle = new Label(
                "Your desktop companion adventure begins here."
        );
        subtitle.setStyle(
                "-fx-font-size: 14px;" +
                "-fx-text-fill: #A6B5A6;"
        );

        Label status = new Label("🦖 Dinosaur system initializing...");
        status.setStyle(
                "-fx-font-size: 16px;" +
                "-fx-text-fill: #8EDB9B;"
        );

        VBox root = new VBox(18, title, subtitle, status);
        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: #111A17;");

        Scene scene = new Scene(root, 900, 600, Color.web("#111A17"));

        stage.setTitle("DinoDig");
        stage.setScene(scene);
        stage.setMinWidth(700);
        stage.setMinHeight(450);
        stage.centerOnScreen();
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
