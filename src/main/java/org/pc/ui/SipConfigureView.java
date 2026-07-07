package org.pc.ui;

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
import org.pc.sip.SipAccountConfig;

import java.util.function.Consumer;

public class SipConfigureView extends VBox {
    private final AuthWebSocketClient authClient;
    private final Account account;
    private final Consumer<SipAccountConfig> configureSuccessHandler;

    public SipConfigureView(AuthWebSocketClient authClient, Account account) {
        this(authClient, account, configuredAccount -> { });
    }

    public SipConfigureView(AuthWebSocketClient authClient, Account account, Consumer<SipAccountConfig> configureSuccessHandler) {
        this.authClient = authClient;
        this.account = account;
        this.configureSuccessHandler = configureSuccessHandler;
        buildView();
    }

    private void buildView() {
        setAlignment(Pos.CENTER);
        setPadding(new Insets(32));
        setSpacing(16);
        setStyle("-fx-background-color: #f6f8fb;");

        Label title = new Label("配置 SIP 账号");
        title.setFont(Font.font(24));

        Label accountLabel = new Label("当前账号: " + account.username());
        accountLabel.setStyle("-fx-text-fill: #6c757d;");

        TextField sipUsernameField = createTextField("SIP 用户");
        TextField sipDomainField = createTextField("SIP 域，例如 example.com");
        PasswordField sipPasswordField = new PasswordField();
        sipPasswordField.setPromptText("SIP 密码");
        sipPasswordField.setMaxWidth(280);

        Button submitButton = new Button("保存并注册到 Kamailio");
        submitButton.setDefaultButton(true);
        submitButton.setPrefWidth(280);

        Label resultLabel = createResultLabel("请输入 SIP 用户、域和密码");
        submitButton.setOnAction(event -> submit(sipUsernameField, sipDomainField, sipPasswordField, submitButton, resultLabel));

        getChildren().addAll(title, accountLabel, sipUsernameField, sipDomainField, sipPasswordField, submitButton, resultLabel);
    }

    private TextField createTextField(String prompt) {
        TextField textField = new TextField();
        textField.setPromptText(prompt);
        textField.setMaxWidth(280);
        return textField;
    }

    private Label createResultLabel(String message) {
        Label resultLabel = new Label(message);
        resultLabel.setWrapText(true);
        resultLabel.setMaxWidth(280);
        resultLabel.setAlignment(Pos.CENTER);
        return resultLabel;
    }

    private void submit(
            TextField sipUsernameField,
            TextField sipDomainField,
            PasswordField sipPasswordField,
            Button submitButton,
            Label resultLabel
    ) {
        String sipUsername = sipUsernameField.getText().trim();
        String sipDomain = sipDomainField.getText().trim();
        String sipPassword = sipPasswordField.getText();

        if (sipUsername.isBlank() || sipDomain.isBlank() || sipPassword.isBlank()) {
            showResult(resultLabel, false, "SIP 用户、域和密码不能为空");
            return;
        }

        submitButton.setDisable(true);
        showResult(resultLabel, true, "正在保存 SIP 配置并注册...");

        authClient.configureSip(account.username(), account.password(), sipUsername, sipDomain, sipPassword)
                .whenComplete((response, throwable) -> Platform.runLater(() -> {
                    submitButton.setDisable(false);
                    if (throwable != null) {
                        showResult(resultLabel, false, "请求失败: " + throwable.getMessage());
                        return;
                    }
                    AuthResponse safeResponse = response == null ? AuthResponse.failure("服务器未返回消息") : response;
                    showResult(resultLabel, safeResponse.success(), safeResponse.message());
                    if (safeResponse.success()) {
                        configureSuccessHandler.accept(new SipAccountConfig(sipUsername, sipDomain, sipPassword));
                    }
                }));
    }

    private void showResult(Label resultLabel, boolean success, String message) {
        resultLabel.setText(message);
        resultLabel.setStyle(success ? "-fx-text-fill: #198754;" : "-fx-text-fill: #dc3545;");
    }
}
