package org.pc.ui;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import org.pc.account.Account;
import org.pc.account.AuthResponse;
import org.pc.account.AuthWebSocketClient;

public class SignInView extends VBox {
    private final AuthWebSocketClient authClient;
    private final Consumer<Account> loginSuccessHandler;

    public SignInView(AuthWebSocketClient authClient) {
        this(authClient, account -> { });
    }

    public SignInView(AuthWebSocketClient authClient, Consumer<Account> loginSuccessHandler) {
        this.authClient = authClient;
        this.loginSuccessHandler = loginSuccessHandler;
        buildView();
    }

    private void buildView() {
        setAlignment(Pos.CENTER);
        setPadding(new Insets(32));
        setSpacing(16);
        setStyle("-fx-background-color: #f6f8fb;");
        showLoginPage();
    }

    private void showLoginPage() {
        getChildren().clear();

        Label title = new Label("SIPVOIP 登录");
        title.setFont(Font.font(24));

        TextField usernameField = createUsernameField();
        PasswordField passwordField = createPasswordField();
        Button loginButton = new Button("登录");
        Button goRegisterButton = new Button("没有账号？去注册");
        Label resultLabel = createResultLabel("请输入用户名和密码登录");

        loginButton.setDefaultButton(true);
        loginButton.setPrefWidth(280);
        goRegisterButton.setPrefWidth(280);
        goRegisterButton.setOnAction(event -> showRegisterPage());
        loginButton.setOnAction(event -> submit(
                true,
                usernameField,
                passwordField,
                resultLabel,
                loginButton,
                goRegisterButton
        ));

        getChildren().addAll(title, usernameField, passwordField, loginButton, goRegisterButton, resultLabel);
    }

    private void showRegisterPage() {
        getChildren().clear();

        Label title = new Label("SIPVOIP 注册");
        title.setFont(Font.font(24));

        TextField usernameField = createUsernameField();
        PasswordField passwordField = createPasswordField();
        Button registerButton = new Button("注册");
        Button goLoginButton = new Button("已有账号？去登录");
        Label resultLabel = createResultLabel("请输入用户名和密码注册");

        registerButton.setDefaultButton(true);
        registerButton.setPrefWidth(280);
        goLoginButton.setPrefWidth(280);
        goLoginButton.setOnAction(event -> showLoginPage());
        registerButton.setOnAction(event -> submit(
                false,
                usernameField,
                passwordField,
                resultLabel,
                registerButton,
                goLoginButton
        ));

        getChildren().addAll(title, usernameField, passwordField, registerButton, goLoginButton, resultLabel);
    }

    private TextField createUsernameField() {
        TextField usernameField = new TextField();
        usernameField.setPromptText("用户名");
        usernameField.setMaxWidth(280);
        return usernameField;
    }

    private PasswordField createPasswordField() {
        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("密码");
        passwordField.setMaxWidth(280);
        return passwordField;
    }

    private Label createResultLabel(String message) {
        Label resultLabel = new Label(message);
        resultLabel.setWrapText(true);
        resultLabel.setMaxWidth(280);
        resultLabel.setAlignment(Pos.CENTER);
        return resultLabel;
    }

    private void submit(
            boolean login,
            TextField usernameField,
            PasswordField passwordField,
            Label resultLabel,
            Button submitButton,
            Button navigationButton
    ) {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();

        if (username.isBlank() || password.isBlank()) {
            showResult(resultLabel, false, "用户名和密码不能为空");
            return;
        }

        setButtonsDisabled(true, submitButton, navigationButton);
        showResult(resultLabel, true, login ? "正在登录..." : "正在注册...");

        CompletableFuture<AuthResponse> future = login
                ? authClient.login(username, password)
                : authClient.register(username, password);

        future.whenComplete((response, throwable) -> Platform.runLater(() -> {
            setButtonsDisabled(false, submitButton, navigationButton);
            if (throwable != null) {
                showResult(resultLabel, false, "请求失败: " + throwable.getMessage());
                return;
            }
            showResult(resultLabel, response.success(), response.message());
            if (login && response.success()) {
                if (response.userId() <= 0) {
                    showResult(resultLabel, false, "登录成功，但服务器未返回用户ID");
                    return;
                }
                loginSuccessHandler.accept(new Account(response.userId(), username, password));
            }
        }));
    }

    private void setButtonsDisabled(boolean disabled, Button submitButton, Button navigationButton) {
        submitButton.setDisable(disabled);
        navigationButton.setDisable(disabled);
    }

    private void showResult(Label resultLabel, boolean success, String message) {
        resultLabel.setText(message);
        resultLabel.setStyle(success ? "-fx-text-fill: #198754;" : "-fx-text-fill: #dc3545;");
    }
}
