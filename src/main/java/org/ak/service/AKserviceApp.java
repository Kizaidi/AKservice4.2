package org.ak.service;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.ak.service.billing.Billing;
import org.ak.service.repository.SubscriptionRepository;
import org.ak.service.service.NotificationService;
import org.ak.service.service.impl.EmailNotification;
import org.ak.service.ui.MainController;
import org.ak.service.util.UserDataGenerator;

import java.net.URL;

/**
 * Точка входа JavaFX-приложения. Жизненный цикл Application:
 * init() (поток запуска, без окна) -> start(Stage) (поток JavaFX Application Thread) -> stop() (при закрытии окна).
 */
@Slf4j
public class AKserviceApp extends Application {
    private static final String JDBC_URL = "jdbc:h2:./data/ak_db";
    private static final String DB_USER = "sa";
    private static final String DB_PASSWORD = "";
    private static final int DEMO_USERS_COUNT = 15;
    private static final long SEED = 2026L;

    private Billing billing;

    /** Подключение к БД H2 и создание сервиса Billing: до появления окна. */
    @Override
    public void init() {
        SubscriptionRepository repository = new SubscriptionRepository(JDBC_URL, DB_USER, DB_PASSWORD);
        repository.initDatabase();
        NotificationService emailService = new EmailNotification();
        billing = new Billing(emailService, repository);

        // Первый запуск: БД пуста -> заполняем тестовыми клиентами (Datafaker), чтобы таблица не была пустой.
        if (billing.getTotalCount() == 0) {
            int created = UserDataGenerator.populate(billing, DEMO_USERS_COUNT, SEED);
            log.info("Первый запуск: сгенерировано клиентов: {}", created);
        }
        log.info("init(): БД готова, клиентов: {}", billing.getTotalCount());
    }

    @Override
    public void start(Stage stage) throws Exception {
        URL fxml = getClass().getResource("/view/main_view.fxml");
        if (fxml == null) {
            throw new IllegalStateException("Файл /view/main_view.fxml не найден в resources");
        }
        FXMLLoader loader = new FXMLLoader(fxml);
        Scene scene = new Scene(loader.load(), 1180, 720);

        MainController controller = loader.getController();
        controller.setBilling(billing);               // внедрение зависимости (DI) в контроллер

        stage.setTitle("AKservice4.2 — панель оператора проката лодок и каяков");
        stage.setMinWidth(980);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.show();
    }

    /** Вызывается при закрытии последнего окна. Соединения JDBC открываются на каждую операцию и закрываются сразу. */
    @Override
    public void stop() {
        log.info("stop(): приложение AKservice4.2 закрыто");
    }

    public static void main(String[] args) {
        launch(args);
    }
}
