package org.ak.service.billing;

import org.ak.service.model.Boat;

/** Строка списка клиентов: email (ключ в БД) + подписка. Нужна, т.к. модель Boat не хранит email. */
public record SubscriptionEntry(String email, Boat subscription) {
}
