package org.ak.service.billing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ak.service.model.Boat;
import org.ak.service.model.CorporateBoatRental;
import org.ak.service.model.IndividualBoatRental;
import org.ak.service.model.Tariff;
import org.ak.service.exception.InsufficientFundsException;
import org.ak.service.repository.SubscriptionRepository;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Методы сервисного слоя, на которые опирается GUI (контроллер ходит только в Billing). */
class BillingGuiSupportTest {

    private Billing billing;

    @BeforeEach
    void setUp() {
        SubscriptionRepository repository = new SubscriptionRepository(
                "jdbc:h2:mem:gui_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        repository.initDatabase();
        billing = new Billing((message, recipient) -> { }, repository);
    }

    @Test
    @DisplayName("Тариф и лицензии сохраняются в БД и восстанавливаются")
    void shouldPersistTariffAndLicenses() throws Exception {
        CorporateBoatRental corp = new CorporateBoatRental("ООО Вектор", "+78120000000", 1000.0, 9000.0, 0.1);
        corp.setTariff(Tariff.PREMIUM);
        corp.setLicenses(2);
        billing.registerSubscription("corp@test.ru", corp);

        Boat loaded = billing.listSubscriptions().get(0).subscription();

        assertInstanceOf(CorporateBoatRental.class, loaded);
        assertEquals(Tariff.PREMIUM, loaded.getTariff());
        assertEquals(2, ((CorporateBoatRental) loaded).getLicenses());
        assertEquals(corp.calculateBillingPrice(), loaded.calculateBillingPrice(), 0.001);
    }

    @Test
    @DisplayName("listSubscriptions: email + подписка, порядок по email")
    void shouldListSubscriptionsWithEmails() throws Exception {
        billing.registerSubscription("b@test.ru", new IndividualBoatRental("B", "+79990000002", 200.0, 0.0));
        billing.registerSubscription("a@test.ru", new IndividualBoatRental("A", "+79990000001", 100.0, 0.0));

        List<SubscriptionEntry> list = billing.listSubscriptions();

        assertEquals(List.of("a@test.ru", "b@test.ru"), list.stream().map(SubscriptionEntry::email).toList());
        assertEquals("A", list.get(0).subscription().getOwnerName());
    }

    @Test
    @DisplayName("Статус оплаты: новая подписка - НЕ ОПЛАЧЕНО, после оплаты - ОПЛАЧЕНО (сохраняется в БД)")
    void shouldTrackPaymentStatus() throws Exception {
        billing.registerSubscription("a@test.ru", new IndividualBoatRental("A", "+79990000001", 1000.0, 5000.0));

        assertFalse(billing.listSubscriptions().get(0).subscription().isPaid(),
                "Сразу после регистрации аренда не оплачена");

        billing.processPaymentByEmail("a@test.ru");

        assertTrue(billing.listSubscriptions().get(0).subscription().isPaid(),
                "После оплаты статус читается из БД как ОПЛАЧЕНО");
    }

    @Test
    @DisplayName("Отклонённая оплата не меняет статус: клиент остаётся НЕ ОПЛАЧЕНО")
    void shouldKeepStatusWhenPaymentRejected() throws Exception {
        billing.registerSubscription("poor@test.ru", new IndividualBoatRental("Poor", "+79990000002", 1000.0, 10.0));

        assertThrows(InsufficientFundsException.class, () -> billing.processPaymentByEmail("poor@test.ru"));
        assertFalse(billing.listSubscriptions().get(0).subscription().isPaid());
    }

    @Test
    @DisplayName("processPaymentByEmail возвращает списанную сумму и уменьшает баланс")
    void shouldReturnChargedAmount() throws Exception {
        billing.registerSubscription("a@test.ru", new IndividualBoatRental("A", "+79990000001", 1000.0, 5000.0));

        double charged = billing.processPaymentByEmail("a@test.ru");

        assertEquals(1000.0, charged, 0.001);
        assertEquals(4000.0, billing.listSubscriptions().get(0).subscription().getBalance(), 0.001);
    }
}
