# AKservice4.2 — ЛР 4, часть 2 (JavaFX + MVC)

Desktop-интерфейс оператора сервиса проката лодок и каяков.
Стек: Java 17+, Maven, JavaFX 21 (Controls / FXML), JDBC (H2), Lombok.

## Запуск
    mvn javafx:run          # графическое окно
    mvn test                # JUnit 5
    mvn package             # fat JAR: java -jar target/akservice4.2-1.0.jar

При первом запуске пустая БД (`./data/ak_db.mv.db`) заполняется 15 клиентами (Datafaker).

## Структура (MVC)
    org.ak.service
    ├── AKserviceApp      точка входа JavaFX (init -> start -> stop)
    ├── Launcher            запускатель для fat JAR
    ├── ui/MainController   Controller: форма, таблица, Alert; без SQL и формул цен
    ├── billing/ model/ exception/ repository/ service/ util/   Model + сервисный слой (из ЛР 4 ч1)
    resources/view/main_view.fxml   View

## Что добавлено в версии 4.2
- таблица GUI: первая колонка «№» (порядковый номер строки) и колонка «Статус оплаты»
- статус оплаты хранится в БД (`rentals.paid`): после оплаты строка переходит в «ОПЛАЧЕНО»
- чёрно-белое оформление: «ОПЛАЧЕНО» — белым по чёрному, «НЕ ОПЛАЧЕНО» — чёрным по белому в рамке

## Что изменено в слое из ЛР 4 ч1
- model: `Tariff` (BASIC 1.0 / STANDARD 1.25 / PREMIUM 1.5), `Boat.tariff`, `CorporateBoatRental.licenses`
- schema.sql: колонки `tariff`, `licenses` (значения по умолчанию сохраняют прежние расчёты)
- repository: `findAllByEmail()`, `markPaid()`; Billing: `listSubscriptions()`, `processPaymentByEmail` возвращает списанную сумму
- `Main` (консоль) заменён на `AKserviceApp`
