package com.dinodig;

import com.dinodig.database.ActivityDatabase;
import com.dinodig.database.ActivityTrackingService;
import com.dinodig.game.ExcavationGameService;
import com.dinodig.browser.BrowserBridgeServer;
import com.dinodig.browser.BrowserTabModel;
import com.dinodig.browser.BrowserEvent;
import com.dinodig.browser.BrowserEventParser;
import com.dinodig.privacy.PrivacyFilter;
import com.dinodig.privacy.PrivacySettings;
import com.dinodig.privacy.PrivacySettingsStore;
import com.dinodig.reaction.ActivityPipeline;
import com.dinodig.reaction.AppSwitchAdapter;
import com.dinodig.reaction.CompanionState;
import com.dinodig.reaction.Posture;
import com.dinodig.reaction.ReactionEngine;
import com.dinodig.tracking.DinoDigTrackingEngine;
import com.dinodig.tracking.TrackingResult;
import com.dinodig.tracking.WindowsShellActivitySource;
import com.dinodig.evolution.DinoEvolutionEngine;
import com.dinodig.evolution.DinoEvolutionProgress;
import com.dinodig.evolution.DinoEvolutionStage;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.animation.ScaleTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.Base64;
import java.sql.SQLException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class DinoDigApp extends Application {

    private BorderPane shell;
    private VBox pageContent;
    private Label pageTitle;
    private Label pageSubtitle;

    private String activePage = "Dashboard";
    private double dinoBounce = 0;

    // Activity tracking and local database
    private ActivityTrackingService trackingService;
    private ExcavationGameService gameService;
    private String excavationFeedback = "Choose a soil patch to begin digging.";
    private long lastAchievementRefreshMinute = -1;
    private ScheduledExecutorService trackingExecutor;
    private volatile TrackingResult latestTrackingResult;

    // App and companion animation lifecycle
    private Timeline idleAnimation;
    private Timeline companionAnimation;
    private Stage companionStage;
    private Timeline dashboardRefresh;
    private Label focusTimeValue;
    private Label switchCountValue;
    private Label moodValue;
    private Label moodCopy;
    private Label dinoStageValue;
    private Label dinoStageCaption;
    private Canvas dashboardDinoCanvas;
    private volatile DinoEvolutionProgress latestEvolutionProgress;
    private final DinoEvolutionEngine evolutionEngine = new DinoEvolutionEngine();
    private volatile PrivacySettings privacySettings = PrivacySettings.defaults();
    private PrivacyFilter privacyFilter;
    private ActivityPipeline activityPipeline;
    private WindowsShellActivitySource windowsShellActivitySource;
    private BrowserBridgeServer browserBridgeServer;
    private BrowserTabModel browserTabModel;
    private String browserToken = "";
    private PrivacySettingsStore privacySettingsStore;
    @Override
public void start(Stage stage) {
        shell = new BorderPane();
        shell.getStyleClass().add("app-shell");
        shell.setLeft(createSidebar());
        shell.setTop(createTopbar());

        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("content-scroll");

        pageContent = new VBox(22);
        pageContent.getStyleClass().add("page-content");

        scroll.setContent(pageContent);
        shell.setCenter(scroll);

        showDashboard();

        Scene scene = new Scene(shell, 1180, 780);
        scene.getStylesheets().add(
                getClass().getResource(
                        "/com/dinodig/dinodig.css"
                ).toExternalForm()
        );

        stage.setTitle("DinoDig");
        stage.setMinWidth(900);
        stage.setMinHeight(650);
        stage.setScene(scene);

        idleAnimation = new Timeline(
                new KeyFrame(Duration.millis(420), event -> {
                    dinoBounce = dinoBounce == 0 ? 3 : 0;
                    shell.requestLayout();
                    renderDashboardDino();
                })
        );

        idleAnimation.setCycleCount(Animation.INDEFINITE);
        idleAnimation.play();

        stage.setOnCloseRequest(event -> {
            stopTracking();
            Platform.exit();
        });

        stage.show();

        showDinoDigDesktopCompanion();

        startTracking();

        dashboardRefresh = new Timeline(
                new KeyFrame(Duration.seconds(2),
                        event -> refreshDashboardData())
        );
        dashboardRefresh.setCycleCount(Animation.INDEFINITE);
        dashboardRefresh.play();

        refreshDashboardData();
    }

    private void startTracking() {
        try {
            String localAppData = System.getenv("LOCALAPPDATA");

            Path dataDirectory = localAppData != null
                    ? Path.of(localAppData, "DinoDig")
                    : Path.of(
                            System.getProperty("user.home"),
                            "AppData", "Local", "DinoDig"
                    );

            Path databasePath =
                    dataDirectory.resolve("dinodig.db");

            privacySettingsStore = new PrivacySettingsStore(
                    dataDirectory.resolve("privacy.properties"));
            privacySettings = privacySettingsStore.load();
            privacyFilter = new PrivacyFilter(() -> privacySettings);
            activityPipeline = new ActivityPipeline(privacyFilter, new ReactionEngine());
            gameService = new ExcavationGameService(databasePath);
            gameService.initialize();
            gameService.setPrivacyFilter(privacyFilter);
            activityPipeline.addListener(event -> {
                try { gameService.record(event); }
                catch (SQLException failure) { System.err.println("DinoDig game save failed: " + failure.getMessage()); }
            });
            browserToken = loadOrCreateBrowserToken(dataDirectory.resolve("browser.token"));
            browserTabModel = new BrowserTabModel();
            try {
                browserBridgeServer = new BrowserBridgeServer(BrowserBridgeServer.DEFAULT_PORT,
                        browserToken, () -> privacyFilter.collectingEvents() && privacyFilter.allowsBrowser(),
                        event -> browserTabModel.accept(event).ifPresent(activityPipeline::submit));
                browserBridgeServer.start();
            } catch (IOException bridgeUnavailable) {
                browserBridgeServer = null;
                System.err.println("DinoDig browser bridge unavailable: "
                        + bridgeUnavailable.getClass().getSimpleName()
                        + ". Core desktop tracking will continue.");
            }
            windowsShellActivitySource = new WindowsShellActivitySource(privacyFilter, activityPipeline::submit);
            windowsShellActivitySource.start();

            ActivityDatabase database =
                    new ActivityDatabase(databasePath);

            DinoDigTrackingEngine engine =
                    new DinoDigTrackingEngine();

            trackingService =
                    new ActivityTrackingService(database, engine);

            trackingService.initialize();
            trackingService.setPrivacyFilter(privacyFilter);

            trackingExecutor =
                    Executors.newSingleThreadScheduledExecutor(task -> {
                        Thread thread = new Thread(
                                task, "DinoDig-Activity-Tracker"
                        );
                        thread.setDaemon(true);
                        return thread;
                    });

            trackingExecutor.scheduleAtFixedRate(() -> {
                try {
                    latestTrackingResult = trackingService.sampleAndPersist();
                    TrackingResult sample = latestTrackingResult;
                    if (sample != null && privacyFilter != null
                            && privacyFilter.collectingEvents()) {
                        sample.applicationChange().flatMap(change ->
                                AppSwitchAdapter.adapt(change, privacyFilter))
                                .ifPresent(activityPipeline::submit);
                        activityPipeline.engine().reportIdle(sample.snapshot().idleSeconds());
                    }

                } catch (SQLException exception) {
                    System.err.println(
                            "DinoDig activity database error: "
                                    + exception.getMessage()
                    );
                }
            }, 0, 1, TimeUnit.SECONDS);

            System.out.println(
                    "DinoDig activity tracking started."
            );

            System.out.println(
                    "Database: " + databasePath
            );

        } catch (IOException | SQLException exception) {
            System.err.println(
                    "Could not initialize DinoDig tracking: "
                            + exception.getMessage()
            );
        }
    }

    private void stopTracking() {
        if (browserBridgeServer != null) {
            browserBridgeServer.close();
            browserBridgeServer = null;
        }
        if (windowsShellActivitySource != null) {
            windowsShellActivitySource.close();
            windowsShellActivitySource = null;
        }
        if (trackingExecutor != null) {
            trackingExecutor.shutdownNow();
            trackingExecutor = null;
        }

        if (idleAnimation != null) {
            idleAnimation.stop();
        }

        if (dashboardRefresh != null) {
            dashboardRefresh.stop();
        }

        if (companionAnimation != null) {
            companionAnimation.stop();
            companionAnimation = null;
        }

        if (companionStage != null) {
            companionStage.close();
            companionStage = null;
        }

        System.out.println("DinoDig tracking stopped.");
    }
    private VBox createSidebar() {
        VBox sidebar = new VBox(10);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(224);
        sidebar.setPadding(new Insets(26, 16, 22, 16));

        HBox brand = new HBox(11);
        brand.setAlignment(Pos.CENTER_LEFT);
        StackPane mark = new StackPane();
        mark.getStyleClass().add("brand-mark");
        Label markText = new Label("D");
        markText.getStyleClass().add("brand-mark-text");
        mark.getChildren().add(markText);
        Label brandName = new Label("DinoDig");
        brandName.getStyleClass().add("brand-name");
        brand.getChildren().addAll(mark, brandName);

        Label section = new Label("YOUR ADVENTURE");
        section.getStyleClass().add("nav-section-label");

        sidebar.getChildren().addAll(brand, spacer(28), section);
        addNav(sidebar, "Dashboard", "01");
        addNav(sidebar, "Excavation", "02");
        addNav(sidebar, "Collection", "03");
        addNav(sidebar, "Activity", "04");

        Region push = new Region();
        VBox.setVgrow(push, Priority.ALWAYS);
        Label privacy = new Label("LOCAL-FIRST PRIVACY");
        privacy.getStyleClass().add("privacy-title");
        Label privacyText = new Label("Your activity stays on this device.");
        privacyText.getStyleClass().add("privacy-copy");
        privacyText.setWrapText(true);
        sidebar.getChildren().addAll(push, privacy, privacyText);
        addNav(sidebar, "Settings", "05");
        return sidebar;
    }

    private void addNav(VBox sidebar, String name, String number) {
        Button button = new Button(number + "    " + name);
        button.getStyleClass().add("nav-button");
        if (name.equals(activePage)) button.getStyleClass().add("nav-button-active");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setOnAction(event -> navigate(name));
        sidebar.getChildren().add(button);
    }

    private HBox createTopbar() {
        HBox top = new HBox();
        top.getStyleClass().add("topbar");
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(18, 30, 18, 30));

        VBox heading = new VBox(3);
        pageTitle = new Label("Dashboard");
        pageTitle.getStyleClass().add("topbar-title");
        pageSubtitle = new Label("A little progress, one discovery at a time.");
        pageSubtitle.getStyleClass().add("topbar-subtitle");
        heading.getChildren().addAll(pageTitle, pageSubtitle);

        Region push = new Region();
        HBox.setHgrow(push, Priority.ALWAYS);
        Label statusDot = new Label("*");
        statusDot.getStyleClass().add("status-dot");
        Label status = new Label("Companion ready");
        status.getStyleClass().add("status-label");
        HBox statusPill = new HBox(8, statusDot, status);
        statusPill.getStyleClass().add("status-pill");
        statusPill.setAlignment(Pos.CENTER);
        top.getChildren().addAll(heading, push, statusPill);
        return top;
    }

    private void navigate(String page) {
        activePage = page;
        shell.setLeft(createSidebar());
        switch (page) {
            case "Dashboard" -> showDashboard();
            case "Excavation" -> showExcavationPage();
            case "Collection" -> showCollectionPage();
            case "Activity" -> showActivityPage();
            case "Settings" -> showSettingsPage();
            default -> showDashboard();
        }
    }

    private void showDashboard() {
        pageTitle.setText("Dashboard");
        pageSubtitle.setText("A little progress, one discovery at a time.");
        pageContent.getChildren().clear();

        HBox welcome = new HBox(20);
        welcome.getStyleClass().add("hero-card");
        welcome.setAlignment(Pos.CENTER_LEFT);
        welcome.setPadding(new Insets(25, 28, 25, 28));

        VBox intro = new VBox(10);
        Label eyebrow = new Label("WELCOME TO YOUR DIG SITE");
        eyebrow.getStyleClass().add("eyebrow");
        Label headline = new Label("Your next discovery\nstarts with today.");
        headline.getStyleClass().add("hero-title");
        Label description = new Label("Stay focused, explore your computer, and help your little companion uncover ancient secrets.");
        description.getStyleClass().add("body-copy");
        description.setWrapText(true);
        description.setMaxWidth(470);
        Button begin = new Button("Explore excavation");
        begin.getStyleClass().add("primary-button");
        begin.setOnAction(event -> navigate("Excavation"));
        intro.getChildren().addAll(eyebrow, headline, description, begin);

        dashboardDinoCanvas = new Canvas(250, 205);
        renderDashboardDino();
        StackPane dinoWrap = new StackPane(dashboardDinoCanvas);
        dinoWrap.setMinWidth(260);
        HBox.setHgrow(intro, Priority.ALWAYS);
        welcome.getChildren().addAll(intro, dinoWrap);

        Label statsHeading = sectionTitle("Your progress", "A snapshot of your adventure");
        HBox stats = new HBox(14,
                statCard("FOCUS TIME", "0 min", "Tracked active time"),
                statCard("APP SWITCHES", "0", "Recent application changes"),
                statCard("DIG PROGRESS", "0%", "First layer untouched"),
                statCard("DINO STAGE", "Egg", "0 minutes of active use"));
        for (javafx.scene.Node node : stats.getChildren()) HBox.setHgrow(node, Priority.ALWAYS);

        HBox lower = new HBox(14);
        VBox progress = new VBox(15);
        progress.getStyleClass().add("panel");
        progress.setPadding(new Insets(22));
        Label progressTitle = new Label("First excavation");
        progressTitle.getStyleClass().add("panel-title");
        Label progressCopy = new Label("Your first fossil is waiting beneath the surface.");
        progressCopy.getStyleClass().add("body-copy");
        ProgressBar bar = new ProgressBar(0);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.getStyleClass().add("dig-progress");
        HBox progressMeta = new HBox();
        Label layer = muted("SURFACE LAYER");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label percent = muted("0 / 100");
        progressMeta.getChildren().addAll(layer, spacer, percent);
        progress.getChildren().addAll(progressTitle, progressCopy, bar, progressMeta);

        VBox companion = new VBox(12);
        companion.getStyleClass().add("panel");
        companion.setPadding(new Insets(22));
        Label companionTitle = new Label("Companion status");
        companionTitle.getStyleClass().add("panel-title");
        moodValue = new Label("Curious and ready");
        moodValue.getStyleClass().add("mood-label");
        moodCopy = new Label("Your dinosaur reacts to supported computer activity and rests when you step away.");
        moodCopy.getStyleClass().add("body-copy");
        moodCopy.setWrapText(true);
        companion.getChildren().addAll(companionTitle, moodValue, moodCopy);
        HBox.setHgrow(progress, Priority.ALWAYS);
        HBox.setHgrow(companion, Priority.ALWAYS);
        lower.getChildren().addAll(progress, companion);

        Label activityTitle = sectionTitle("Recent discoveries", "Your latest milestones will show up here");
        HBox empty = new HBox(12);
        empty.getStyleClass().add("empty-row");
        Label emptyMark = new Label("*");
        emptyMark.getStyleClass().add("empty-mark");
        VBox emptyText = new VBox(3, new Label("The story begins here"), muted("No discoveries yet. Your first one is just ahead."));
        ((Label) emptyText.getChildren().get(0)).getStyleClass().add("panel-title");
        empty.getChildren().addAll(emptyMark, emptyText);

        pageContent.getChildren().addAll(welcome, statsHeading, stats, lower, activityTitle, empty);
    }

    private void refreshDashboardData() {
        if (trackingService == null) {
            if (moodValue != null) {
                moodValue.setText("Tracker unavailable");
                moodCopy.setText("DinoDig could not initialize activity tracking.");
            }
            return;
        }

        try {
            long totalSeconds = trackingService.getTotalActiveSeconds();
            latestEvolutionProgress = evolutionEngine.calculate(totalSeconds);
            long activeMinute = totalSeconds / 60;
            if (gameService != null && !privacySettings.paused() && !privacySettings.privateMode()
                    && activeMinute != lastAchievementRefreshMinute) {
                gameService.refreshAchievements(totalSeconds);
                lastAchievementRefreshMinute = activeMinute;
            }
            if (dinoStageValue != null) {
                dinoStageValue.setText(latestEvolutionProgress.stage().displayName());
            }
            if (dinoStageCaption != null) {
                dinoStageCaption.setText(latestEvolutionProgress.stageProgress() >= 1.0
                        ? "Fully grown" : Math.round(latestEvolutionProgress.stageProgress() * 100)
                        + "% through this stage");
            }
            renderDashboardDino();
            long hours = totalSeconds / 3600;
            long minutes = (totalSeconds % 3600) / 60;

            if (focusTimeValue != null) {
                focusTimeValue.setText(hours > 0
                        ? hours + "h " + minutes + "m"
                        : minutes + " min");
            }

            if (switchCountValue != null) {
                int switches = trackingService.getRecentApplicationChanges(1000).size();
                switchCountValue.setText(String.valueOf(switches));
            }

            TrackingResult result = latestTrackingResult;
            if (result != null && moodValue != null) {
                if (result.snapshot().userActive()) {
                    moodValue.setText("Full of energy");
                    moodCopy.setText("You are active. Your little companion is enjoying the adventure.");
                } else {
                    moodValue.setText("Taking a rest");
                    moodCopy.setText("Your computer has been idle. Your dinosaur is resting too.");
                }
            }
        } catch (SQLException exception) {
            System.err.println("Could not refresh DinoDig dashboard: " + exception.getMessage());
        }
    }


    private String loadOrCreateBrowserToken(Path tokenFile) throws IOException {
        if (Files.isRegularFile(tokenFile)) {
            String existing = Files.readString(tokenFile).trim();
            if (existing.length() >= 32) return existing;
        }
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String generated = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Files.createDirectories(tokenFile.toAbsolutePath().getParent());
        Files.writeString(tokenFile, generated, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        return generated;
    }


    private void showSettingsPage() {
        pageTitle.setText("Settings");
        pageSubtitle.setText("Control what DinoDig can observe on this device.");
        pageContent.getChildren().clear();
        VBox panel = new VBox(14);
        panel.getStyleClass().add("panel");
        panel.setPadding(new Insets(24));
        Label heading = new Label("Privacy & tracking");
        heading.getStyleClass().add("panel-title");
        CheckBox paused = new CheckBox("Pause all tracking and active-time counting");
        CheckBox privateMode = new CheckBox("Private Mode (active time only; no events or reactions)");
        CheckBox files = new CheckBox("Detect supported file activity");
        CheckBox folders = new CheckBox("Detect Windows Explorer folder navigation");
        CheckBox browser = new CheckBox("Detect browser tab activity");
        paused.setSelected(privacySettings.paused());
        privateMode.setSelected(privacySettings.privateMode());
        files.setSelected(privacySettings.fileTracking());
        folders.setSelected(privacySettings.folderTracking());
        browser.setSelected(privacySettings.browserTracking());
        Button save = new Button("Save privacy settings");
        save.getStyleClass().add("primary-button");
        Label status = new Label("Settings are stored locally on this device.");

        TextField appExclusion = new TextField();
        appExclusion.setPromptText("Executable to exclude, e.g. game.exe");
        TextField folderExclusion = new TextField();
        folderExclusion.setPromptText("Folder path to exclude, e.g. C:\\Users\\You\\Private");
        Label exclusionsHeading = new Label("Exclusions");
        exclusionsHeading.getStyleClass().add("panel-title");
        VBox exclusions = new VBox(8);
        for (String app : privacySettings.excludedApps()) exclusions.getChildren().add(muted("Excluded app: " + app));
        for (String folder : privacySettings.excludedFolders()) exclusions.getChildren().add(muted("Excluded folder: " + folder));
        Button addApp = new Button("Add app exclusion");
        addApp.setOnAction(event -> {
            if (!appExclusion.getText().isBlank()) {
                var apps = new java.util.HashSet<>(privacySettings.excludedApps());
                apps.add(appExclusion.getText().trim().toLowerCase(java.util.Locale.ROOT));
                privacySettings = privacySettings.withExcludedApps(apps);
                try { privacySettingsStore.save(privacySettings); status.setText("App exclusion saved."); appExclusion.clear(); showSettingsPage(); }
                catch (IOException failure) { status.setText("Could not save exclusion: " + failure.getMessage()); }
            }
        });
        Button addFolder = new Button("Add folder exclusion");
        addFolder.setOnAction(event -> {
            if (!folderExclusion.getText().isBlank()) {
                var foldersList = new java.util.ArrayList<>(privacySettings.excludedFolders());
                foldersList.add(folderExclusion.getText().trim());
                privacySettings = privacySettings.withExcludedFolders(foldersList);
                try { privacySettingsStore.save(privacySettings); status.setText("Folder exclusion saved."); folderExclusion.clear(); showSettingsPage(); }
                catch (IOException failure) { status.setText("Could not save exclusion: " + failure.getMessage()); }
            }
        });
        save.setOnAction(event -> {
            PrivacySettings updated = new PrivacySettings(paused.isSelected(),
                    privateMode.isSelected(), files.isSelected(), folders.isSelected(),
                    browser.isSelected(), privacySettings.excludedApps(), privacySettings.excludedFolders());
            try {
                privacySettingsStore.save(updated);
                boolean resetBrowserSession = privacySettings.paused() != updated.paused()
                        || privacySettings.privateMode() != updated.privateMode()
                        || privacySettings.browserTracking() != updated.browserTracking();
                privacySettings = updated;
                if (resetBrowserSession && browserTabModel != null) browserTabModel = new BrowserTabModel();
                status.setText("Privacy settings saved.");
            } catch (IOException ex) {
                status.setText("Could not save settings: " + ex.getMessage());
            }
        });

        Label browserTitle = new Label("Chrome / Edge connection");
        browserTitle.getStyleClass().add("panel-title");
        Label instructions = new Label("Load the browser-extension folder as an unpacked extension. Paste this connection key into its settings. The key stays on this device.");
        instructions.setWrapText(true);
        Label token = new Label(browserToken);
        token.setWrapText(true);
        token.setStyle("-fx-font-family: monospace; -fx-font-size: 11px;");
        Button copy = new Button("Copy connection key");
        copy.setOnAction(event -> {
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(browserToken);
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
            status.setText("Connection key copied.");
        });

        Button deleteHistory = new Button("Delete all local activity and game progress");
        deleteHistory.setOnAction(event -> {
            Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                    "This permanently deletes active-time totals, app-switch history, activity categories, excavation points and fossil discoveries from this device. Continue?",
                    ButtonType.CANCEL, ButtonType.OK);
            confirmation.setHeaderText("Delete DinoDig history?");
            confirmation.showAndWait().filter(choice -> choice == ButtonType.OK).ifPresent(choice -> {
                try {
                    if (trackingService != null) trackingService.deleteHistory();
                    if (gameService != null) gameService.deleteProgress();
                    lastAchievementRefreshMinute = -1;
                    status.setText("Local activity and game progress deleted.");
                    refreshDashboardData();
                } catch (SQLException failure) {
                    status.setText("Could not delete all data: " + failure.getMessage());
                }
            });
        });
        panel.getChildren().addAll(heading, paused, privateMode, files, folders, browser,
                save, status, new Separator(), exclusionsHeading, appExclusion, addApp,
                folderExclusion, addFolder, exclusions, new Separator(), browserTitle,
                instructions, token, copy, new Separator(), deleteHistory);
        pageContent.getChildren().add(panel);
    }

    private void showExcavationPage() {
        pageTitle.setText("Excavation");
        pageSubtitle.setText("Dig through layered soil. Your discoveries are saved locally.");
        pageContent.getChildren().clear();
        try {
            var snapshot = gameService.snapshot();
            var site = gameService.digSiteSnapshot();
            VBox panel = new VBox(16);
            panel.getStyleClass().add("panel");
            panel.setPadding(new Insets(24));

            Label eyebrow = new Label("FIELD SITE 01  /  PREHISTORIC BASIN");
            eyebrow.getStyleClass().add("eyebrow");
            Label points = new Label(snapshot.points() + " excavation points");
            points.getStyleClass().add("hero-title");
            Label progressText = new Label(snapshot.nextFossil() == null
                    ? "Every fossil in this collection has been discovered."
                    : snapshot.pointsToNext() + " points until " + snapshot.nextFossil().name());
            progressText.getStyleClass().add("body-copy");
            ProgressBar progress = new ProgressBar(snapshot.progress());
            progress.getStyleClass().add("dig-progress");
            progress.setMaxWidth(Double.MAX_VALUE);

            Label layerTitle = new Label(site.currentLayer() >= 0
                    ? "Excavation layer " + (site.currentLayer() + 1)
                    : site.completedLayers() == site.totalLayers() ? "Site fully excavated" : "Next layer locked");
            layerTitle.getStyleClass().add("panel-title");
            Label instruction = new Label(site.currentLayer() >= 0
                    ? "Choose any untouched patch. Each patch can be cleared once."
                    : "Earn " + site.pointsNeeded() + " more exploration points to unlock the next soil layer.");
            instruction.getStyleClass().add("body-copy");
            instruction.setWrapText(true);

            GridPane grid = new GridPane();
            grid.setHgap(10);
            grid.setVgap(10);
            grid.setAlignment(Pos.CENTER);
            for (int i = 0; i < 9; i++) {
                final int tileIndex = i;
                boolean dug = site.dugTiles().contains(i);
                Button tile = new Button(dug ? "✓\nCLEARED" : "▦\nDIG");
                tile.getStyleClass().add(dug ? "dig-tile-cleared" : "dig-tile");
                tile.setPrefSize(112, 82);
                tile.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
                tile.setDisable(site.currentLayer() < 0 || dug);
                tile.setOnAction(event -> {
                    try {
                        var result = gameService.digTile(tileIndex);
                        excavationFeedback = result.message();
                        if (result.accepted()) {
                            tile.setDisable(true);
                            tile.getStyleClass().remove("dig-tile");
                            tile.getStyleClass().add("dig-tile-cleared");
                            tile.setText("✓\\nCLEARED");
                            ScaleTransition reveal = new ScaleTransition(Duration.millis(170), tile);
                            reveal.setFromX(1.0);
                            reveal.setFromY(1.0);
                            reveal.setToX(0.88);
                            reveal.setToY(0.88);
                            reveal.setAutoReverse(true);
                            reveal.setCycleCount(2);
                            reveal.setOnFinished(done -> showExcavationPage());
                            reveal.play();
                        } else {
                            showExcavationPage();
                        }
                    } catch (SQLException failure) {
                        excavationFeedback = "The soil could not be saved: " + failure.getMessage();
                        showExcavationPage();
                    }
                });
                grid.add(tile, i % 3, i / 3);
            }

            if (excavationFeedback.startsWith("Fossil discovered:")) {
                Label reveal = new Label("✦  NEW FOSSIL REVEALED  ✦");
                reveal.getStyleClass().add("fossil-reveal");
                panel.getChildren().add(reveal);
            }
            Label feedback = new Label(excavationFeedback);
            feedback.getStyleClass().add("dig-feedback");
            feedback.setWrapText(true);
            Label layerProgress = muted(site.completedLayers() + " of " + site.totalLayers()
                    + " layers completed  •  " + site.dugTiles().size() + " / 9 patches cleared");
            Button collection = new Button("View fossil collection");
            collection.getStyleClass().add("primary-button");
            collection.setOnAction(event -> navigate("Collection"));
            panel.getChildren().addAll(eyebrow, points, progressText, progress,
                    layerTitle, instruction, grid, feedback, layerProgress, collection);
            pageContent.getChildren().add(panel);

            sectionTitle("Site discoveries", snapshot.discovered().size() + " of "
                    + snapshot.totalFossils() + " fossils found");
            if (snapshot.discovered().isEmpty()) {
                pageContent.getChildren().add(emptyMessage("No fossils uncovered yet",
                        "Keep exploring naturally. Activity earns points; digging clears the site but does not generate points."));
            } else {
                for (var fossil : snapshot.discovered()) {
                    pageContent.getChildren().add(fossilCard(fossil.name(), fossil.description(), fossil.detail()));
                }
            }
        } catch (SQLException ex) {
            pageContent.getChildren().add(emptyMessage("Excavation unavailable", ex.getMessage()));
        }
    }

    private void showCollectionPage() {
        pageTitle.setText("Fossil collection");
        pageSubtitle.setText("A growing museum of discoveries earned through real activity.");
        pageContent.getChildren().clear();
        try {
            var snapshot = gameService.snapshot();
            HBox summary = new HBox(14);
            summary.getStyleClass().add("panel");
            summary.setPadding(new Insets(20));
            Label count = new Label(snapshot.discovered().size() + " / " + snapshot.totalFossils() + " discovered");
            count.getStyleClass().add("hero-title");
            Label points = muted(snapshot.points() + " total excavation points");
            summary.getChildren().add(new VBox(6, count, points));
            pageContent.getChildren().add(summary);
            if (snapshot.discovered().isEmpty()) pageContent.getChildren().add(emptyMessage("Your museum is waiting", "The first fossil is waiting beneath the surface. Visit Excavation to see your progress."));
            else for (var fossil : snapshot.discovered()) pageContent.getChildren().add(fossilCard(fossil.name(), fossil.description(), fossil.detail()));
            if (snapshot.nextFossil() != null) {
                String requirement = snapshot.pointsToNext() + " more points and excavation layer "
                        + snapshot.nextFossil().requiredLayer() + " completed to reveal it.";
                pageContent.getChildren().add(fossilCard("Awaiting discovery: " + snapshot.nextFossil().name(),
                        snapshot.nextFossil().description(), requirement));
            }
            var achievements = gameService.achievements();
            sectionTitle("Adventure achievements", achievements.size() + " milestones earned");
            if (achievements.isEmpty()) {
                pageContent.getChildren().add(emptyMessage("Your first milestone awaits",
                        "Dig a soil patch, complete an excavation layer, discover a fossil or grow your dinosaur through genuine active use."));
            } else {
                for (var achievement : achievements) {
                    pageContent.getChildren().add(achievementCard(achievement.title(),
                            achievement.description(), achievement.unlockedAt().toString().replace('T', ' ').replace("Z", " UTC")));
                }
            }
        } catch (SQLException ex) {
            pageContent.getChildren().add(emptyMessage("Collection unavailable", ex.getMessage()));
        }
    }

    private void showActivityPage() {
        pageTitle.setText("Activity");
        pageSubtitle.setText("A privacy-conscious summary. File names, folder paths, URLs and page titles are not stored here.");
        pageContent.getChildren().clear();
        try {
            long seconds = trackingService == null ? 0 : trackingService.getTotalActiveSeconds();
            long hours = seconds / 3600;
            long minutes = (seconds % 3600) / 60;
            VBox summary = new VBox(8);
            summary.getStyleClass().add("panel");
            summary.setPadding(new Insets(22));
            Label time = new Label(hours + "h " + minutes + "m active time");
            time.getStyleClass().add("hero-title");
            Label note = muted("Active time is accumulated across sessions while DinoDig is running. Private Mode still counts active time but does not record activity events.");
            note.setWrapText(true);
            summary.getChildren().addAll(time, note);
            pageContent.getChildren().add(summary);
            var events = gameService.recentActivity(40);
            sectionTitle("Recent supported activity", events.size() + " recent event categories");
            if (events.isEmpty()) pageContent.getChildren().add(emptyMessage("No activity events yet", "Events appear when an enabled and supported activity source detects something."));
            else for (var item : events) {
                HBox row = new HBox(12);
                row.getStyleClass().add("empty-row");
                row.setAlignment(Pos.CENTER_LEFT);
                Label kind = new Label(item.kind().replace('_', ' '));
                kind.getStyleClass().add("panel-title");
                Label when = muted(item.occurredAt().toString().replace('T', ' ').replace("Z", " UTC"));
                Region push = new Region();
                HBox.setHgrow(push, Priority.ALWAYS);
                row.getChildren().addAll(kind, push, when);
                pageContent.getChildren().add(row);
            }
        } catch (SQLException ex) {
            pageContent.getChildren().add(emptyMessage("Activity unavailable", ex.getMessage()));
        }
    }

    private VBox achievementCard(String name, String description, String unlockedAt) {
        VBox card = new VBox(6);
        card.getStyleClass().add("achievement-card");
        Label title = new Label("✦  " + name);
        title.getStyleClass().add("achievement-title");
        Label copy = muted(description);
        copy.setWrapText(true);
        Label date = muted("Unlocked " + unlockedAt);
        card.getChildren().addAll(title, copy, date);
        return card;
    }

    private VBox fossilCard(String name, String description, String detail) {
        VBox card = new VBox(7);
        card.getStyleClass().add("panel");
        card.setPadding(new Insets(18));
        Label title = new Label(name);
        title.getStyleClass().add("panel-title");
        Label copy = muted(description + " " + detail);
        copy.setWrapText(true);
        card.getChildren().addAll(title, copy);
        return card;
    }

    private VBox emptyMessage(String title, String detail) {
        VBox card = new VBox(7);
        card.getStyleClass().add("empty-row");
        Label heading = new Label(title);
        heading.getStyleClass().add("panel-title");
        Label copy = muted(detail);
        copy.setWrapText(true);
        card.getChildren().addAll(heading, copy);
        return card;
    }

    private void showSimplePage(String title, String subtitle, String message, String detail) {
        pageTitle.setText(title);
        pageSubtitle.setText(subtitle);
        pageContent.getChildren().clear();
        VBox panel = new VBox(14);
        panel.getStyleClass().add("panel");
        panel.setPadding(new Insets(30));
        Label heading = new Label(message);
        heading.getStyleClass().add("hero-title");
        Label copy = new Label(detail);
        copy.getStyleClass().add("body-copy");
        copy.setWrapText(true);
        copy.setMaxWidth(650);
        panel.getChildren().addAll(heading, copy);
        pageContent.getChildren().add(panel);
    }

    private VBox statCard(String label, String value, String caption) {
        VBox card = new VBox(9);
        card.getStyleClass().add("stat-card");
        Label name = muted(label);
        Label number = new Label(value);
        if (label.equals("FOCUS TIME")) focusTimeValue = number;
        if (label.equals("APP SWITCHES")) switchCountValue = number;
        if (label.equals("DINO STAGE")) dinoStageValue = number;
        number.getStyleClass().add("stat-value");
        Label note = muted(caption);
        if (label.equals("DINO STAGE")) dinoStageCaption = note;
        card.getChildren().addAll(name, number, note);
        return card;
    }

    private Label sectionTitle(String title, String subtitle) {
        Label heading = new Label(title);
        heading.getStyleClass().add("section-title");
        Label sub = muted(subtitle);
        VBox group = new VBox(4, heading, sub);
        pageContent.getChildren().add(group);
        return heading;
    }

    private Label muted(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("muted-copy");
        return label;
    }

    private Region spacer(double height) {
        Region region = new Region();
        region.setMinHeight(height);
        region.setPrefHeight(height);
        return region;
    }

    public static void main(String[] args) {
        launch(args);
    }

    /*
     * Separate transparent desktop pet. This is intentionally independent
     * of the dashboard content and can be moved by dragging the dinosaur.
     */
    private void showDinoDigDesktopCompanion() {
        Platform.runLater(() -> {
            Canvas canvas = new Canvas(190, 150);
            GraphicsContext g = canvas.getGraphicsContext2D();

            Stage pet = new Stage(StageStyle.TRANSPARENT);
            StackPane root = new StackPane(canvas);
            root.setAlignment(Pos.CENTER);
            root.setStyle("-fx-background-color: transparent;");
            Scene scene = new Scene(root, 190, 150, Color.TRANSPARENT);
            pet.setScene(scene);
            pet.setAlwaysOnTop(true);
            pet.setResizable(false);
            pet.setTitle("DinoDig Companion");

            double[] drag = new double[4];
            canvas.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
                drag[0] = e.getScreenX();
                drag[1] = e.getScreenY();
                drag[2] = pet.getX();
                drag[3] = pet.getY();
            });
            canvas.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
                pet.setX(drag[2] + e.getScreenX() - drag[0]);
                pet.setY(drag[3] + e.getScreenY() - drag[1]);
            });

            final double[] phase = {0};
            companionStage = pet;

            pet.setOnCloseRequest(event -> {
                if (companionAnimation != null) {
                    companionAnimation.stop();
                    companionAnimation = null;
                }
                companionStage = null;
            });

            companionAnimation = new Timeline(
                    new KeyFrame(Duration.millis(45), e -> {
                        phase[0] += 0.10;

                        boolean active =
                                latestTrackingResult != null
                                && latestTrackingResult.snapshot().userActive();

                        double bounce = active ? 4.5 : 2.5;
                        boolean blink =
                                ((int) (phase[0] * 2.0) % 42) < 2;

                        drawDinoDigPet(g, Math.sin(phase[0]) * bounce, blink,
                                currentEvolutionProgress(), currentCompanionState());
                        renderDashboardDino();
                    })
            );
            companionAnimation.setCycleCount(Animation.INDEFINITE);
            drawDinoDigPet(g, 0, false, currentEvolutionProgress(), currentCompanionState());

            // Place near the lower-right corner of the primary screen.
            javafx.geometry.Rectangle2D bounds =
                javafx.stage.Screen.getPrimary().getVisualBounds();
            pet.setX(bounds.getMaxX() - 215);
            pet.setY(bounds.getMaxY() - 180);
            pet.show();
            companionAnimation.play();
        });
    }

    private DinoEvolutionProgress currentEvolutionProgress() {
        DinoEvolutionProgress progress = latestEvolutionProgress;
        return progress != null ? progress : evolutionEngine.calculate(0);
    }

    private CompanionState currentCompanionState() {
        return activityPipeline == null
                ? new CompanionState(Posture.AWAKE, java.util.Optional.empty())
                : activityPipeline.engine().state();
    }

    private void renderDashboardDino() {
        if (dashboardDinoCanvas == null) return;
        GraphicsContext graphics = dashboardDinoCanvas.getGraphicsContext2D();
        graphics.save();
        graphics.scale(dashboardDinoCanvas.getWidth() / 190.0,
                dashboardDinoCanvas.getHeight() / 150.0);
        drawDinoDigPet(graphics, dinoBounce, false,
                currentEvolutionProgress(), currentCompanionState());
        graphics.restore();
    }

    private void drawDinoDigPet(
            GraphicsContext g,
            double bob,
            boolean blink,
            DinoEvolutionProgress evolution,
            CompanionState companionState) {

        g.clearRect(0, 0, 190, 150);
        g.save();
        g.translate(0, bob);
        applyCompanionPose(g, companionState);

        DinoEvolutionStage stage = evolution.stage();

        // Egg, cracking and hatching have their own silhouettes.
        if (stage == DinoEvolutionStage.EGG
                || stage == DinoEvolutionStage.CRACKING) {

            g.setFill(Color.rgb(0, 0, 0, 0.20));
            g.fillOval(49, 126, 92, 10);

            g.setFill(Color.web("#E9D9B8"));
            g.fillOval(57, 43, 76, 87);

            g.setFill(Color.web("#F6EBD2"));
            g.fillOval(65, 49, 60, 73);

            if (stage == DinoEvolutionStage.CRACKING) {
                g.setStroke(Color.web("#9B8057"));
                g.setLineWidth(3);
                g.strokePolyline(
                        new double[]{91, 82, 94, 86, 100},
                        new double[]{47, 62, 69, 82, 94},
                        5
                );
            }

            g.restore();
            return;
        }

        if (stage == DinoEvolutionStage.HATCHING) {
            g.setFill(Color.rgb(0, 0, 0, 0.20));
            g.fillOval(49, 126, 92, 10);

            // Two broken eggshell halves.
            g.setFill(Color.web("#E9D9B8"));
            g.fillArc(48, 70, 53, 65, 15, 155, javafx.scene.shape.ArcType.ROUND);
            g.fillArc(94, 70, 53, 65, 10, 155, javafx.scene.shape.ArcType.ROUND);

            // Tiny hatchling emerging from the shell.
            g.setFill(Color.web("#62C978"));
            g.fillOval(72, 51, 55, 55);
            g.fillOval(105, 76, 31, 22);

            g.setFill(Color.WHITE);
            g.fillOval(91, 65, 13, 17);
            g.setFill(Color.web("#173B2A"));
            g.fillOval(97, 70, 6, 9);

            g.setFill(Color.web("#E98F78"));
            g.fillOval(124, 84, 5, 4);

            g.restore();
            return;
        }

        // The same dinosaur grows visibly through baby, young and adult.
        double scale = switch (stage) {
            case BABY -> 0.58;
            case YOUNG -> 0.78;
            case ADULT -> 0.88 + (0.12 * evolution.stageProgress());
            default -> 0.58;
        };

        g.translate(95, 78);
        g.scale(scale, scale);
        g.translate(-95, -78);

        // Soft ground shadow.
        g.setFill(Color.rgb(0, 0, 0, 0.20));
        g.fillOval(35, 126, 120, 12);

        // Tail.
        g.setFill(Color.web("#398B54"));
        g.fillRoundRect(27, 86, 48, 23, 12, 12);
        g.fillOval(20, 91, 22, 18);

        // Body and cream belly.
        g.setFill(Color.web("#55B96D"));
        g.fillRoundRect(48, 72, 91, 57, 25, 25);
        g.setFill(Color.web("#F1DDB0"));
        g.fillOval(75, 91, 52, 37);

        // Legs.
        g.setFill(Color.web("#398B54"));
        g.fillRoundRect(60, 113, 25, 20, 10, 10);
        g.fillRoundRect(108, 113, 25, 20, 10, 10);
        g.setFill(Color.web("#F1DDB0"));
        g.fillRoundRect(57, 127, 31, 8, 5, 5);
        g.fillRoundRect(105, 127, 31, 8, 5, 5);

        // Head.
        g.setFill(Color.web("#62C978"));
        g.fillOval(48, 23, 100, 82);
        g.fillOval(111, 55, 39, 30);

        // Back spikes.
        g.setFill(Color.web("#267447"));
        g.fillPolygon(new double[]{64, 72, 83}, new double[]{37, 15, 42}, 3);
        g.fillPolygon(new double[]{82, 92, 103}, new double[]{27, 7, 36}, 3);
        g.fillPolygon(new double[]{102, 112, 123}, new double[]{27, 9, 39}, 3);

        // Eyes and muzzle.
        g.setFill(Color.WHITE);
        if (blink) {
            g.setStroke(Color.web("#17452D"));
            g.setLineWidth(3);
            g.strokeLine(87, 58, 101, 58);
            g.strokeLine(119, 57, 132, 57);
        } else {
            g.fillOval(83, 46, 22, 27);
            g.fillOval(116, 45, 22, 27);
            g.setFill(Color.web("#173B2A"));
            g.fillOval(91, 54, 10, 15);
            g.fillOval(124, 53, 10, 15);
            g.setFill(Color.WHITE);
            g.fillOval(93, 55, 4, 5);
            g.fillOval(126, 54, 4, 5);
        }

        g.setFill(Color.web("#E98F78"));
        g.fillOval(139, 72, 5, 4);
        g.setStroke(Color.web("#24583A"));
        g.setLineWidth(2);
        g.strokeArc(108, 68, 24, 15, 205, 130, javafx.scene.shape.ArcType.OPEN);

        // Small cheek highlight.
        g.setFill(Color.rgb(255, 190, 170, 0.65));
        g.fillOval(70, 76, 13, 7);

        g.restore();
    }

    /** Applies small, distinct body gestures while keeping both views in sync. */
    private void applyCompanionPose(GraphicsContext g, CompanionState state) {
        g.translate(95, 78);
        if (state.posture() == Posture.SITTING) {
            g.scale(1.0, 0.90);
        } else if (state.posture() == Posture.SLEEPING) {
            g.rotate(7);
            g.scale(0.96, 0.88);
        }

        var active = state.reaction().orElse(null);
        if (active != null) {
            double p = active.progress(System.currentTimeMillis());
            double pulse = Math.sin(Math.PI * p);
            switch (active.reaction()) {
                case SNIFF_FILE -> { g.translate(4 * pulse, 1 * pulse); g.rotate(5 * pulse); }
                case FILE_CLOSE_NOD -> { g.translate(0, 3 * pulse); g.rotate(7 * pulse); }
                case HEAD_TURN, TURN_TO_TAB -> g.rotate(
                        (active.direction() == com.dinodig.event.Direction.LEFT ? -11 : 11) * pulse);
                case LOOK_BACK -> g.rotate(
                        (active.direction() == com.dinodig.event.Direction.LEFT ? 10 : -10) * pulse);
                case INVESTIGATE -> { g.translate(6 * pulse, 0); g.scale(1 + 0.025 * pulse, 1); }
                case DIG -> { g.translate(0, -5 * Math.abs(Math.sin(p * Math.PI * 4)) * pulse); g.rotate(4 * pulse); }
                case LOOK_UP -> g.translate(0, -7 * pulse);
                case TAB_EXPLORE -> g.translate(5 * pulse, -3 * pulse);
                case TAB_CLOSE -> g.rotate(-5 * pulse);
                case GLANCE_AT_APP -> g.rotate(4 * pulse);
                case WAKE_UP -> { g.translate(0, -8 * pulse); g.scale(1 + 0.04 * pulse, 1 + 0.04 * pulse); }
            }
        }
        g.translate(-95, -78);
    }
}

