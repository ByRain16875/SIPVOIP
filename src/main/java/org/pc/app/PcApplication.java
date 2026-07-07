package org.pc.app;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.pc.account.Account;
import org.pc.account.AuthWebSocketClient;
import org.pc.session.AppContext;
import org.pc.session.UserSession;
import org.pc.sip.SipAccountConfig;
import org.pc.ui.HomeView;
import org.pc.ui.SignInView;
import org.pc.ui.SipConfigureView;

import java.time.Instant;

public class PcApplication extends Application {
    private static final double WIDTH = 420;
    private static final double HEIGHT = 420;
    private static final double HOME_WIDTH = 960;
    private static final double HOME_HEIGHT = 640;

    private final AuthWebSocketClient authClient = new AuthWebSocketClient();
    private AppContext appContext;
    private Stage primaryStage;

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        SignInView signInView = new SignInView(authClient, this::showSipConfigureView);
        Scene scene = new Scene(signInView, WIDTH, HEIGHT);

        stage.setTitle("SIPVOIP 登录/注册");
        stage.setScene(scene);
        stage.show();
    }

    private void showSipConfigureView(Account account) {
        primaryStage.getScene().setRoot(new SipConfigureView(authClient, account, sipConfig -> showHomeView(account, sipConfig)));
        primaryStage.setTitle("SIPVOIP SIP配置");
    }

    private void showHomeView(Account account, SipAccountConfig sipConfig) {
        shutdownAppContext();
        UserSession session = createUserSession(account, sipConfig);
        appContext = new AppContext(session);
        appContext.start();

        primaryStage.getScene().setRoot(new HomeView(appContext));
        primaryStage.setTitle("SIPVOIP 聊天");
        primaryStage.setWidth(HOME_WIDTH);
        primaryStage.setHeight(HOME_HEIGHT);
        primaryStage.centerOnScreen();
    }

    @Override
    public void stop() {
        shutdownAppContext();
    }

    private void shutdownAppContext() {
        if (appContext == null) {
            return;
        }
        appContext.shutdown();
        appContext = null;
    }

    private static UserSession createUserSession(Account account, SipAccountConfig sipConfig) {
        String username = account == null || account.username() == null || account.username().isBlank()
                ? "anonymous"
                : account.username().trim();
        long userId = account == null || account.userId() <= 0 ? 0L : account.userId();
        return new UserSession(userId, username, username, "", sipConfig, Instant.now());
    }

    public static void main(String[] args) {
        launch(args);
    }
}
