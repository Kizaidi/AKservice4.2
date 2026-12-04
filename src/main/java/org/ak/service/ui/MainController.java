package org.ak.service.ui;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;
import lombok.extern.slf4j.Slf4j;
import org.ak.service.billing.Billing;
import org.ak.service.billing.SubscriptionEntry;
import org.ak.service.exception.DataAccessException;
import org.ak.service.exception.DuplicateSubscriptionException;
import org.ak.service.exception.InsufficientFundsException;
import org.ak.service.exception.InvalidEmailException;
import org.ak.service.exception.InvalidPhoneException;
import org.ak.service.exception.InvalidPromoCodeException;
import org.ak.service.exception.InvalidSubscriptionException;
import org.ak.service.exception.PromoCodeExpiredException;
import org.ak.service.exception.SubscriptionNotFoundException;
import org.ak.service.model.Boat;
import org.ak.service.model.CorporateBoatRental;
import org.ak.service.model.IndividualBoatRental;
import org.ak.service.model.Option;
import org.ak.service.model.RentalType;
import org.ak.service.model.Tariff;

import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Controller из MVC. Не содержит SQL и формул расчёта цен: читает поля формы,
 * собирает объект подписки и обращается ТОЛЬКО к сервисному слою Billing.
 * View - view/main_view.fxml, Model - классы пакета model.
 */
@Slf4j
public class MainController {
    // Фиксированные опции формы (название + цена, руб.)
    private static final Option OPT_LIFEJACKET = new Option("Спасательный жилет", 150.0);
    private static final Option OPT_GPS = new Option("GPS-трекер", 250.0);
    private static final Option OPT_INSURANCE = new Option("Страховка", 300.0);

    // ---------- View: элементы из main_view.fxml ----------
    // Стили чёрно-белых «плашек» статуса оплаты
    private static final String STYLE_PAID =
            "-fx-background-color: black; -fx-text-fill: white; -fx-font-weight: bold; -fx-alignment: CENTER;";
    private static final String STYLE_UNPAID =
            "-fx-background-color: white; -fx-text-fill: black; -fx-border-color: black; "
                    + "-fx-border-width: 1; -fx-alignment: CENTER;";

    @FXML private TableView<SubscriptionEntry> table;
    @FXML private TableColumn<SubscriptionEntry, String> colNum;
    @FXML private TableColumn<SubscriptionEntry, String> colEmail;
    @FXML private TableColumn<SubscriptionEntry, String> colPhone;
    @FXML private TableColumn<SubscriptionEntry, String> colOwner;
    @FXML private TableColumn<SubscriptionEntry, String> colType;
    @FXML private TableColumn<SubscriptionEntry, String> colTariff;
    @FXML private TableColumn<SubscriptionEntry, String> colPrice;
    @FXML private TableColumn<SubscriptionEntry, String> colBalance;
    @FXML private TableColumn<SubscriptionEntry, String> colStatus;
    @FXML private TableColumn<SubscriptionEntry, String> colOptions;

    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private TextField ownerField;
    @FXML private TextField basePriceField;
    @FXML private TextField balanceField;
    @FXML private TextField licensesField;
    @FXML private TextField discountField;
    @FXML private ComboBox<RentalType> typeCombo;
    @FXML private ComboBox<Tariff> tariffCombo;
    @FXML private CheckBox lifejacketCheck;
    @FXML private CheckBox gpsCheck;
    @FXML private CheckBox insuranceCheck;
    @FXML private TextField payEmailField;

    @FXML private Label clientsLabel;
    @FXML private Label typesLabel;
    @FXML private Label revenueLabel;

    /** Данные таблицы: изменение списка автоматически перерисовывает TableView. */
    private final ObservableList<SubscriptionEntry> rows = FXCollections.observableArrayList();

    private Billing billing;

    /** Вызывается FXMLLoader после загрузки разметки (Billing на этот момент ещё не передан). */
    @FXML
    private void initialize() {
        // Колонка № - порядковый номер строки: значение берётся из позиции строки в таблице
        colNum.setCellValueFactory(c -> new ReadOnlyStringWrapper(""));
        colNum.setSortable(false);
        colNum.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || getTableRow() == null || getTableRow().getItem() == null
                        ? null : String.valueOf(getIndex() + 1));
                setStyle("-fx-alignment: CENTER;");
            }
        });

        colEmail.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().email()));
        colPhone.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().subscription().getPhone()));
        colOwner.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().subscription().getOwnerName()));
        colType.setCellValueFactory(c -> new ReadOnlyStringWrapper(typeTitle(c.getValue().subscription().getRentalType())));
        colTariff.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().subscription().getTariff().name()));
        colPrice.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                money(c.getValue().subscription().calculateBillingPrice())));
        colBalance.setCellValueFactory(c -> new ReadOnlyStringWrapper(money(c.getValue().subscription().getBalance())));
        colOptions.setCellValueFactory(c -> new ReadOnlyStringWrapper(optionsTitle(c.getValue().subscription())));

        // Колонка статуса оплаты: чёрно-белая индикация (ОПЛАЧЕНО - инверсия, НЕ ОПЛАЧЕНО - рамка)
        colStatus.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().subscription().isPaid() ? "ОПЛАЧЕНО" : "НЕ ОПЛАЧЕНО"));
        colStatus.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(status);
                    setStyle("ОПЛАЧЕНО".equals(status) ? STYLE_PAID : STYLE_UNPAID);
                }
            }
        });
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setItems(rows);
        table.setPlaceholder(new Label("В базе данных нет подписок"));

        typeCombo.getItems().setAll(RentalType.values());
        typeCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(RentalType type) {
                return type == null ? "" : (type == RentalType.CORPORATE ? "CORPORATE (компания)" : "USER (физлицо)");
            }

            @Override
            public RentalType fromString(String string) {
                return null;
            }
        });
        typeCombo.setValue(RentalType.INDIVIDUAL);
        tariffCombo.getItems().setAll(Tariff.values());
        tariffCombo.setValue(Tariff.BASIC);

        // Лицензии и корпоративная скидка активны только для корпоративной подписки
        licensesField.disableProperty().bind(typeCombo.valueProperty().isNotEqualTo(RentalType.CORPORATE));
        discountField.disableProperty().bind(typeCombo.valueProperty().isNotEqualTo(RentalType.CORPORATE));

        lifejacketCheck.setText(optionLabel(OPT_LIFEJACKET));
        gpsCheck.setText(optionLabel(OPT_GPS));
        insuranceCheck.setText(optionLabel(OPT_INSURANCE));

        // Выбор строки подставляет email в поле оплаты
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            if (selected != null) {
                payEmailField.setText(selected.email());
            }
        });
    }

    /** Dependency Injection: сервис передаёт точка входа (AKserviceApp), контроллер сам БД не создаёт. */
    public void setBilling(Billing billing) {
        this.billing = billing;
        refresh();
    }

    // ---------- обработчики событий ----------

    @FXML
    private void onRegister() {
        try {
            String email = emailField.getText().trim();
            String phone = phoneField.getText().trim();
            String owner = ownerField.getText().trim();
            double basePrice = parseDouble(basePriceField.getText(), "Базовая цена");
            double balance = parseDouble(balanceField.getText(), "Баланс");

            Boat subscription;
            if (typeCombo.getValue() == RentalType.CORPORATE) {
                double discount = parseDouble(discountField.getText(), "Скидка, %") / 100.0;
                CorporateBoatRental corporate = new CorporateBoatRental(owner, phone, basePrice, balance, discount);
                corporate.setLicenses(parseInt(licensesField.getText(), "Лицензий"));
                subscription = corporate;
            } else {
                subscription = new IndividualBoatRental(owner, phone, basePrice, balance);
            }
            subscription.setTariff(tariffCombo.getValue());
            if (lifejacketCheck.isSelected()) {
                subscription.addOption(OPT_LIFEJACKET);
            }
            if (gpsCheck.isSelected()) {
                subscription.addOption(OPT_GPS);
            }
            if (insuranceCheck.isSelected()) {
                subscription.addOption(OPT_INSURANCE);
            }

            billing.registerSubscription(email, subscription);

            clearForm();
            refresh();
        } catch (DuplicateSubscriptionException e) {
            showAlert(Alert.AlertType.WARNING, "Клиент уже существует", e.getMessage());
        } catch (InvalidSubscriptionException | InvalidEmailException | InvalidPhoneException
                 | InvalidPromoCodeException | NumberFormatException e) {
            showAlert(Alert.AlertType.WARNING, "Некорректные данные", e.getMessage());
        } catch (DataAccessException e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка базы данных", e.getMessage());
        } catch (RuntimeException e) {
            log.error("Непредвиденная ошибка при регистрации", e);
            showAlert(Alert.AlertType.ERROR, "Непредвиденная ошибка", String.valueOf(e.getMessage()));
        }
    }

    @FXML
    private void onPay() {
        String email = payEmailField.getText() == null ? "" : payEmailField.getText().trim();
        if (email.isEmpty() && table.getSelectionModel().getSelectedItem() != null) {
            email = table.getSelectionModel().getSelectedItem().email();
        }
        if (email.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Оплата", "Выберите клиента в таблице или введите email.");
            return;
        }
        try {
            double charged = billing.processPaymentByEmail(email);
            showAlert(Alert.AlertType.INFORMATION, "Оплата проведена",
                    String.format(Locale.US,
                            "С клиента %s списано %.2f руб.%nСтатус аренды изменён на «ОПЛАЧЕНО».%n"
                                    + "Уведомление об оплате отправлено на email.",
                            email, charged));
            refresh();
        } catch (SubscriptionNotFoundException | PromoCodeExpiredException | InsufficientFundsException e) {
            showAlert(Alert.AlertType.WARNING, "Оплата отклонена", e.getMessage());
        } catch (DataAccessException e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка базы данных", e.getMessage());
        } catch (RuntimeException e) {
            log.error("Непредвиденная ошибка при оплате", e);
            showAlert(Alert.AlertType.ERROR, "Непредвиденная ошибка", String.valueOf(e.getMessage()));
        }
    }

    // ---------- обновление View ----------

    /** Перечитывает данные из БД (через Billing), обновляет таблицу и панель аналитики. */
    private void refresh() {
        try {
            rows.setAll(billing.listSubscriptions());
            clientsLabel.setText("Активных клиентов: " + billing.getTotalCount());
            typesLabel.setText(String.format("Физлиц: %d | Корпоративных: %d",
                    billing.countByRentalType(IndividualBoatRental.class),
                    billing.countByRentalType(CorporateBoatRental.class)));
            revenueLabel.setText("Прогнозируемая выручка: " + money(billing.calculateTotalRevenue()));
        } catch (DataAccessException e) {
            showAlert(Alert.AlertType.ERROR, "Не удалось загрузить данные", e.getMessage());
        }
    }

    private void clearForm() {
        emailField.clear();
        phoneField.clear();
        ownerField.clear();
        basePriceField.clear();
        balanceField.setText("10000");
        licensesField.setText("1");
        discountField.setText("10");
        typeCombo.setValue(RentalType.INDIVIDUAL);
        tariffCombo.setValue(Tariff.BASIC);
        lifejacketCheck.setSelected(false);
        gpsCheck.setSelected(false);
        insuranceCheck.setSelected(false);
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        if (table.getScene() != null) {
            alert.initOwner(table.getScene().getWindow());
        }
        alert.showAndWait();
    }

    // ---------- форматирование и разбор ввода ----------

    private static double parseDouble(String text, String field) {
        if (text == null || text.isBlank()) {
            throw new NumberFormatException("Поле «" + field + "» не заполнено");
        }
        try {
            double value = Double.parseDouble(text.trim().replace(',', '.'));
            if (!Double.isFinite(value)) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException e) {
            throw new NumberFormatException("Поле «" + field + "»: введите число, а не «" + text.trim() + "»");
        }
    }

    private static int parseInt(String text, String field) {
        if (text == null || text.isBlank()) {
            throw new NumberFormatException("Поле «" + field + "» не заполнено");
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            throw new NumberFormatException("Поле «" + field + "»: введите целое число, а не «" + text.trim() + "»");
        }
    }

    private static String money(double value) {
        return String.format(Locale.US, "%.2f руб.", value);
    }

    private static String optionLabel(Option option) {
        return String.format(Locale.US, "%s (+%.0f руб.)", option.getName(), option.getPrice());
    }

    private static String typeTitle(RentalType type) {
        return type == RentalType.CORPORATE ? "Корпоративная" : "Личная";
    }

    private static String optionsTitle(Boat boat) {
        String names = boat.getAppliedOptions().stream().map(Option::getName).collect(Collectors.joining(", "));
        return names.isEmpty() ? "—" : names;
    }
}
