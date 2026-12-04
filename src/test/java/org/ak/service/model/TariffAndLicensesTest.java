package org.ak.service.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ak.service.exception.InvalidSubscriptionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Тарифные планы и количество лицензий (новое в ЛР 4 ч2). */
class TariffAndLicensesTest {

    @Test
    @DisplayName("По умолчанию тариф BASIC и 1 лицензия: цена как в ЛР 4 ч1")
    void shouldKeepOldPricesByDefault() {
        Boat boat = new IndividualBoatRental("Иван", "+79990000000", 1000.0, 0.0);
        assertEquals(Tariff.BASIC, boat.getTariff());
        assertEquals(1000.0, boat.calculateBillingPrice(), 0.001);
    }

    @Test
    @DisplayName("PREMIUM физлицо: 1000 x 1.5 + 200 = 1700")
    void shouldApplyTariffMultiplier() {
        Boat boat = IndividualBoatRental.builder().ownerName("Иван").phone("+79990000000")
                .basePrice(1000.0).balance(0.0).option(new Option("GPS-трекер", 200.0)).build();
        boat.setTariff(Tariff.PREMIUM);
        assertEquals(1700.0, boat.calculateBillingPrice(), 0.001);
    }

    @Test
    @DisplayName("Корпоративная: STANDARD, 3 лицензии, скидка 10 %: (1000 x 1.25 x 3 + 100) x 0.9 = 3465")
    void shouldApplyLicensesAndTariff() {
        CorporateBoatRental corp = CorporateBoatRental.builder().ownerName("ООО Вектор").phone("+78120000000")
                .basePrice(1000.0).balance(0.0).corporateDiscount(0.1)
                .option(new Option("Страховка", 100.0)).build();
        corp.setTariff(Tariff.STANDARD);
        corp.setLicenses(3);
        assertEquals(3465.0, corp.calculateBillingPrice(), 0.001);
    }

    @Test
    @DisplayName("Лицензий < 1 и пустой тариф -> InvalidSubscriptionException")
    void shouldRejectInvalidValues() {
        CorporateBoatRental corp = new CorporateBoatRental("ООО", "+78120000000", 1000.0, 0.0, 0.1);
        assertThrows(InvalidSubscriptionException.class, () -> corp.setLicenses(0));
        assertThrows(InvalidSubscriptionException.class, () -> corp.setTariff(null));
    }
}
