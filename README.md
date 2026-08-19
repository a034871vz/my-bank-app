# my-bank-app

Мультимодульное микросервисное приложение **«Банк»** на Java 21 и Spring Boot.

Проект демонстрирует микросервисную архитектуру с OAuth 2.0, Kubernetes, Helm, PostgreSQL и взаимодействием сервисов через Kubernetes Service Discovery.

---

# Структура проекта

| Подпроект               | Описание                           |
| ----------------------- | ---------------------------------- |
| `front-ui`              | Веб-интерфейс банка (Thymeleaf)    |
| `gateway-api`           | API Gateway (Spring Cloud Gateway) |
| `accounts-service`      | Управление аккаунтами и балансами  |
| `cash-service`          | Пополнение и снятие средств        |
| `transfer-service`      | Переводы между счетами             |
| `notifications-service` | Уведомления о банковских операциях |

Инфраструктура Kubernetes:

| Компонент          | Назначение                                    |
| ------------------ | --------------------------------------------- |
| PostgreSQL         | Хранение данных микросервисов и Keycloak      |
| Keycloak           | OAuth 2.0 / OpenID Connect сервер авторизации |
| Kubernetes Service | Service Discovery и DNS между микросервисами  |
| ConfigMap          | Конфигурация микросервисов                    |
| Secret             | Пароли и секреты                              |
| Helm               | Развёртывание приложения                      |
| StatefulSet        | Развёртывание PostgreSQL                      |
| Deployment         | Развёртывание микросервисов                   |

---

# Архитектура

В Kubernetes Service Discovery реализуется штатными средствами Kubernetes.

Каждый микросервис имеет собственный Kubernetes Service:

* `accounts-service:8080`
* `cash-service:8080`
* `transfer-service:8080`
* `notifications-service:8080`
* `gateway-api:8081`
* `keycloak:8080`
* `postgres:5432`

```mermaid
flowchart LR

    User([Пользователь])

    Front[front-ui]
    Gateway[gateway-api]

    Accounts[accounts-service]
    Cash[cash-service]
    Transfer[transfer-service]
    Notifications[notifications-service]

    Keycloak[(Keycloak)]
    PostgreSQL[(PostgreSQL)]

    User --> Front

    Front --> Gateway

    Gateway --> Accounts
    Gateway --> Cash
    Gateway --> Transfer

    Cash --> Accounts
    Cash --> Notifications

    Transfer --> Accounts
    Transfer --> Notifications

    Front -. OAuth2 .-> Keycloak

    Accounts --> PostgreSQL
    Cash --> PostgreSQL
    Transfer --> PostgreSQL
    Notifications --> PostgreSQL
    Keycloak --> PostgreSQL
```

---

# Service Discovery

Каждый микросервис разворачивается вместе с Kubernetes Service.

Например:

```text
http://accounts-service:8080
http://cash-service:8080
http://transfer-service:8080
http://notifications-service:8080
http://gateway-api:8081
```

Kubernetes DNS автоматически разрешает эти имена внутри namespace.

Например:

```text
cash-service.bank.svc.cluster.local
```

может использоваться как полное DNS-имя сервиса.

В приложении достаточно использовать короткие имена:

```text
http://accounts-service:8080
```

---

# Потоки авторизации

```mermaid
sequenceDiagram

    participant User
    participant Front
    participant Keycloak
    participant Gateway
    participant Accounts
    participant Cash
    participant Transfer
    participant Notifications

    User->>Front: Открывает приложение

    Front->>Keycloak: Authorization Code Flow
    Keycloak-->>Front: JWT Access Token

    Front->>Gateway: REST request + JWT

    Gateway->>Accounts: JWT пользователя
    Gateway->>Cash: JWT пользователя
    Gateway->>Transfer: JWT пользователя

    Cash->>Keycloak: Client Credentials
    Keycloak-->>Cash: Service JWT
    Cash->>Accounts: Service JWT

    Cash->>Keycloak: Client Credentials
    Keycloak-->>Cash: Service JWT
    Cash->>Notifications: Service JWT

    Transfer->>Keycloak: Client Credentials
    Keycloak-->>Transfer: Service JWT
    Transfer->>Accounts: Service JWT

    Transfer->>Keycloak: Client Credentials
    Keycloak-->>Transfer: Service JWT
    Transfer->>Notifications: Service JWT
```

---

# OAuth 2.0

Для пользовательской авторизации используется Keycloak.

Front UI использует:

```text
Authorization Code Flow
```

Микросервисы используют:

```text
Client Credentials Flow
```

JWT пользователя передаётся по цепочке:

```text
Front UI
    ↓
Gateway API
    ↓
Microservice
```

Для межсервисного взаимодействия используются отдельные OAuth 2.0 clients.

Например:

```text
cash-service
transfer-service
accounts-service
notifications-service
```

Каждый сервис получает собственный access token через Client Credentials Flow.

Права сервисов ограничиваются ролями Keycloak.

---

# Helm

Для развёртывания используется Helm.

Проект состоит из umbrella chart и subcharts:

```text
helm/
└── bank/
    ├── Chart.yaml
    ├── values.yaml
    ├── templates/
    │   └── tests/
    └── charts/
        ├── postgres/
        ├── keycloak/
        ├── accounts-service/
        ├── cash-service/
        ├── transfer-service/
        ├── notifications-service/
        ├── gateway-api/
        └── front-ui/
```

Микросервисы и инфраструктурные компоненты оформлены в виде Helm subcharts.

Все компоненты объединены общим umbrella chart.

---

# Kubernetes-ресурсы

Для микросервисов используются:

```text
Deployment
Service
ConfigMap
Secret
```

Для PostgreSQL используется:

```text
StatefulSet
Service
PersistentVolumeClaim
Secret
ConfigMap
```

Для Keycloak используются:

```text
Deployment
Service
Secret
ConfigMap
```

---

# Externalized Configuration

Конфигурация микросервисов передаётся через Kubernetes ConfigMap.

Секретные значения хранятся в Kubernetes Secret.

Например:

```text
POSTGRES_HOST=postgres
POSTGRES_DB=bankdb
POSTGRES_SCHEMA=accounts
```

Секретные значения:

```text
POSTGRES_PASSWORD
ACCOUNTS_SERVICE_SECRET
CASH_SERVICE_SECRET
TRANSFER_SERVICE_SECRET
```

не должны храниться непосредственно в Java-коде.

---

# База данных

PostgreSQL разворачивается в Kubernetes как StatefulSet.

Используется база:

```text
bankdb
```

Микросервисы используют отдельные PostgreSQL schemas:

```text
accounts
cash
transfer
notifications
keycloak
```

Таким образом реализован подход Database per Service на уровне схем PostgreSQL.

PostgreSQL использует PersistentVolumeClaim, поэтому данные сохраняются независимо от перезапуска Pod.

---

# Liquibase

Миграции базы данных выполняются с помощью Liquibase.

Для каждого микросервиса используется собственная схема PostgreSQL.

Например:

```text
accounts-service -> accounts
cash-service -> cash
transfer-service -> transfer
notifications-service -> notifications
```

Начальные схемы PostgreSQL создаются при инициализации пустого data directory.

> Важно: Kubernetes ConfigMap с `init.sql` монтируется в стандартную директорию PostgreSQL `/docker-entrypoint-initdb.d/`. Скрипты из этой директории выполняются только при первой инициализации пустого каталога данных. При существующем PVC повторно они не выполняются.

---

# Функциональность

## Front UI

* Авторизация через Keycloak
* Просмотр аккаунта
* Редактирование имени и фамилии
* Редактирование даты рождения
* Просмотр баланса
* Пополнение счёта
* Снятие средств
* Перевод средств между счетами

---

## Gateway API

* Единая точка входа
* Маршрутизация запросов
* Проверка JWT
* Передача пользовательского JWT в микросервисы

Gateway используется как Spring Cloud Gateway.

В Kubernetes он доступен через Kubernetes Service и внешний способ доступа, настроенный для локального кластера.

---

## Accounts Service

* Хранение пользователей
* Хранение баланса
* Автоматическое создание аккаунта
* Редактирование данных аккаунта
* Получение списка аккаунтов
* Изменение баланса
* Идемпотентная обработка операций

---

## Cash Service

* Пополнение счёта
* Снятие средств
* Проверка достаточности средств
* Взаимодействие с Accounts
* Отправка уведомлений
* Saga Pattern
* Outbox Pattern

---

## Transfer Service

* Переводы между пользователями
* Проверка самоперевода
* Проверка баланса
* Снятие средств со счёта отправителя
* Пополнение счёта получателя
* Saga Pattern
* Компенсация ошибок
* Outbox Pattern
* Отправка уведомлений

---

## Notifications Service

* Получение уведомлений
* Идемпотентная обработка
* Логирование банковских операций

---

# Технологии

* Java 21
* Spring Boot 3.4
* Spring MVC
* Spring Data JPA
* Spring Security
* Spring OAuth2 Client
* Spring OAuth2 Resource Server
* Spring Cloud Gateway
* PostgreSQL
* Liquibase
* Keycloak
* Kubernetes
* Helm
* Docker
* Maven
* Thymeleaf
* JUnit 5
* Mockito
* Testcontainers
* Spring Cloud Contract
* Lombok

---

# Запуск локальной инфраструктуры

Для локальной разработки без Kubernetes может использоваться Docker Compose.

Docker Compose нужен только для запуска локальной инфраструктуры, например:

```text
PostgreSQL
Keycloak
```

Пример запуска:

```bash
docker compose -f docker-compose-local.yml up -d
```

После запуска:

```text
PostgreSQL: localhost:5432
Keycloak:   localhost:8082
```

Микросервисы при этом можно запускать из IDE или через Maven.

---

# Запуск приложения через Kubernetes

Перед началом работы необходимо запустить локальный Kubernetes.

Например, в Rancher Desktop необходимо включить Kubernetes.

Проверить доступность кластера:

```bash
kubectl cluster-info
```

Проверить nodes:

```bash
kubectl get nodes
```

---

# Namespace

Создать namespace:

```bash
kubectl create namespace bank
```

Если namespace уже существует, повторно создавать его не требуется.

Проверить:

```bash
kubectl get namespaces
```

---

# Сборка Docker-образов

Перед развёртыванием микросервисов необходимо собрать Java-проект:

```bash
mvn clean package -DskipTests
```

Затем собрать Docker-образы микросервисов:

```bash
docker build -t accounts-service:latest -f accounts-service/Dockerfile .
docker build -t cash-service:latest -f cash-service/Dockerfile .
docker build -t transfer-service:latest -f transfer-service/Dockerfile .
docker build -t notifications-service:latest -f notifications-service/Dockerfile .
docker build -t gateway-api:latest -f gateway-api/Dockerfile .
docker build -t front-ui:latest -f front-ui/Dockerfile .
```

Если используется локальный Kubernetes, Docker-образы должны быть доступны Kubernetes runtime.

---

# Проверка Helm Chart

Перед установкой рекомендуется выполнить:

```bash
helm lint ./helm/bank
```

Проверить итоговый Kubernetes YAML:

```bash
helm template bank ./helm/bank
```

Также можно проверить конкретный тестовый manifest:

```bash
helm template bank ./helm/bank | Select-String "helm.sh/hook"
```

Для проверки upgrade без применения изменений:

```bash
helm upgrade --dry-run bank ./helm/bank -n bank
```

---

# Установка приложения

Установить umbrella chart:

```bash
helm install bank ./helm/bank \
  --namespace bank \
  --create-namespace
```

Или использовать универсальный вариант:

```bash
helm upgrade --install bank ./helm/bank \
  --namespace bank \
  --create-namespace
```

Проверить release:

```bash
helm list -n bank
```

Проверить ресурсы:

```bash
kubectl get all -n bank
```

---

# Обновление приложения

После изменения конфигурации или Helm chart:

```bash
helm upgrade bank ./helm/bank \
  --namespace bank
```

Или:

```bash
helm upgrade --install bank ./helm/bank \
  --namespace bank
```

После обновления рекомендуется проверить состояние:

```bash
kubectl get pods -n bank
```

---

# Удаление приложения

Удалить Helm release:

```bash
helm uninstall bank -n bank
```

Удалить namespace:

```bash
kubectl delete namespace bank
```

> При удалении namespace Kubernetes удалит находящиеся в нём ресурсы. PersistentVolume зависит от используемого StorageClass и политики reclaim.

---

# Проверка состояния Kubernetes

Посмотреть Pods:

```bash
kubectl get pods -n bank
```

Посмотреть Services:

```bash
kubectl get svc -n bank
```

Посмотреть Deployments:

```bash
kubectl get deployments -n bank
```

Посмотреть StatefulSets:

```bash
kubectl get statefulsets -n bank
```

Посмотреть PVC:

```bash
kubectl get pvc -n bank
```

Посмотреть все ресурсы:

```bash
kubectl get all -n bank
```

---

# Логи

Логи конкретного сервиса:

```bash
kubectl logs -n bank deployment/accounts-service
```

Для cash:

```bash
kubectl logs -n bank deployment/cash-service
```

Для transfer:

```bash
kubectl logs -n bank deployment/transfer-service
```

Для notifications:

```bash
kubectl logs -n bank deployment/notifications-service
```

Для gateway:

```bash
kubectl logs -n bank deployment/gateway-api
```

Для Keycloak:

```bash
kubectl logs -n bank deployment/keycloak
```

Для PostgreSQL:

```bash
kubectl logs -n bank statefulset/postgres
```

---

# Доступ к сервисам

Микросервисы внутри Kubernetes используют Kubernetes DNS.

Например:

```text
http://accounts-service:8080
http://cash-service:8080
http://transfer-service:8080
http://notifications-service:8080
```

Gateway обращается к микросервисам через их Kubernetes Service.

Front UI обращается к Gateway через Kubernetes Service:

```text
http://gateway-api:8081
```

или через внешний адрес Gateway, если Front UI запускается вне Kubernetes.

Для локального доступа к сервису можно использовать `kubectl port-forward`.

Например:

```bash
kubectl port-forward -n bank svc/gateway-api 8081:8081
```

После этого Gateway будет доступен локально по адресу:

```text
http://localhost:8081
```

---

# Доступ к Keycloak

Keycloak внутри Kubernetes доступен сервисам по адресу:

```text
http://keycloak:8080
```

Issuer realm:

```text
http://keycloak:8080/realms/bank-realm
```

JWK Set:

```text
http://keycloak:8080/realms/bank-realm/protocol/openid-connect/certs
```

Token endpoint:

```text
http://keycloak:8080/realms/bank-realm/protocol/openid-connect/token
```

Для доступа к административной консоли с локального компьютера можно выполнить:

```bash
kubectl port-forward -n bank svc/keycloak 8080:8080
```

После этого:

```text
http://localhost:8080/admin
```

---

# Keycloak

В Kubernetes Keycloak разворачивается как Helm subchart umbrella chart.

Используется realm:

```text
bank-realm
```

Realm импортируется из файла:

```text
bank-realm.json
```

через ConfigMap и параметр:

```yaml
importRealm:
  enabled: true
```

В realm настроены OAuth 2.0 clients:

* `front-ui`
* `accounts-service`
* `cash-service`
* `transfer-service`
* `notifications-service`

Используемые роли:

* `user`
* `accounts`
* `cash`
* `transfer`
* `notifications`

---

# Создание пользователя Keycloak

Открыть административную консоль Keycloak:

```text
http://localhost:8080/admin
```

После входа:

```text
Realm
    ↓
bank-realm
    ↓
Users
    ↓
Add User
```

Создать пользователя и назначить ему роль:

```text
user
```

Учётные данные администратора задаются через Helm values и Kubernetes Secret.

---

# Helm values

Основная конфигурация всех компонентов находится в umbrella chart:

```text
helm/bank/values.yaml
```

В нём задаются:

* включение/выключение subcharts;
* Docker images;
* PostgreSQL;
* Keycloak;
* Kubernetes Services;
* переменные окружения;
* ConfigMaps;
* Secrets;
* количество реплик;
* ресурсы контейнеров;
* настройки Gateway;
* настройки Front UI.

Например:

```yaml
accounts-service:
  enabled: true

cash-service:
  enabled: true

transfer-service:
  enabled: true

notifications-service:
  enabled: true

gateway-api:
  enabled: true

front-ui:
  enabled: true
```

Для PostgreSQL в umbrella chart также задаётся Service:

```yaml
postgres:
  service:
    type: ClusterIP
    port: 5432
```

---

# Развёртывание отдельных сервисов

Несмотря на наличие umbrella chart, каждый subchart может использоваться отдельно.

Например:

```bash
helm install accounts-service ./helm/bank/charts/accounts-service \
  --namespace bank
```

Аналогично:

```bash
helm install cash-service ./helm/bank/charts/cash-service \
  --namespace bank
```

Однако для полноценного запуска приложения рекомендуется использовать umbrella chart:

```bash
helm upgrade --install bank ./helm/bank \
  --namespace bank \
  --create-namespace
```

---

# Helm Tests

Для проверки развёрнутого Helm release используются встроенные Helm Tests.

Helm Test представляет собой Kubernetes resource, обычно Pod, помеченный специальной аннотацией:

```yaml
annotations:
  "helm.sh/hook": test
```

Такой Pod запускается командой:

```bash
helm test bank -n bank
```

Результат теста определяется кодом завершения контейнера:

```text
exit code 0     -> тест пройден
exit code != 0  -> тест не пройден
```

Helm Tests находятся в директории:

```text
helm/bank/templates/tests/
```

Для данного проекта используются тесты доступности основных компонентов приложения.

Примерная структура:

```text
helm/bank/
└── templates/
    └── tests/
        ├── test-postgres.yaml
        ├── test-accounts.yaml
        ├── test-cash.yaml
        ├── test-front.yaml
        ├── test-gateway.yaml
        ├── test-keycloak.yaml
        ├── test-notifications.yaml
        └── test-transfer.yaml
```

---

# Запуск Helm Tests

Перед запуском тестов release должен быть установлен:

```bash
helm list -n bank
```

После установки или обновления release запускаются тесты:

```bash
helm test bank -n bank
```

Пример успешного результата:

```text
NAME: bank
LAST DEPLOYED: Wed Aug 19 21:47:23 2026
NAMESPACE: bank
STATUS: deployed
REVISION: 8
DESCRIPTION: Upgrade complete

TEST SUITE:     postgres-test
Phase:          Succeeded

TEST SUITE:     bank-accounts-test
Phase:          Succeeded

TEST SUITE:     bank-cash-test
Phase:          Succeeded

TEST SUITE:     bank-front-test
Phase:          Succeeded

TEST SUITE:     bank-gateway-test
Phase:          Succeeded

TEST SUITE:     bank-keycloak-test
Phase:          Succeeded

TEST SUITE:     bank-notifications-test
Phase:          Succeeded

TEST SUITE:     bank-transfer-test
Phase:          Succeeded
```

Если все тесты имеют:

```text
Phase: Succeeded
```

это означает, что Helm Test успешно завершил все зарегистрированные тестовые Pod.

---

# Проверка тестовых Pod

После выполнения:

```bash
helm test bank -n bank
```

можно посмотреть тестовые Pod:

```bash
kubectl get pods -n bank
```

Например:

```text
NAME                                      READY   STATUS      RESTARTS   AGE
accounts-service-...                      1/1     Running     0          10m
cash-service-...                          1/1     Running     0          10m
gateway-api-...                           1/1     Running     0          10m
keycloak-...                              1/1     Running     0          10m
postgres-0                                1/1     Running     0          10m
bank-accounts-test                        0/1     Completed   0          20s
bank-cash-test                            0/1     Completed   0          18s
bank-front-test                           0/1     Completed   0          16s
bank-gateway-test                         0/1     Completed   0          14s
bank-keycloak-test                        0/1     Completed   0          12s
bank-notifications-test                   0/1     Completed   0          10s
bank-transfer-test                        0/1     Completed   0          8s
postgres-test                             0/1     Completed   0          22s
```

Статус:

```text
Completed
```

является нормальным результатом для тестового Pod.

Тестовый Pod запускает команду, проверяет доступность сервиса и завершается.

---

# Логи Helm Tests

Для просмотра логов конкретного теста:

```bash
kubectl logs -n bank bank-accounts-test
```

Например:

```bash
kubectl logs -n bank postgres-test
```

или:

```bash
kubectl logs -n bank bank-gateway-test
```

Если тест использует `wget` или другую команду проверки HTTP, успешное выполнение команды означает завершение контейнера с `exit code 0`.

---

# Обновление Helm Tests

Если в `templates/tests/` был добавлен новый тест, необходимо обновить Helm release:

```bash
helm upgrade bank ./helm/bank \
  --namespace bank
```

или:

```bash
helm upgrade --install bank ./helm/bank \
  --namespace bank
```

После этого можно запустить:

```bash
helm test bank -n bank
```

Helm покажет все тестовые suites, которые присутствуют в текущей версии release.

---

# Проверка Helm Tests без установки

Перед применением изменений можно проверить, что тестовые шаблоны корректно рендерятся:

```bash
helm template bank ./helm/bank
```

Также можно использовать:

```bash
helm upgrade --dry-run bank ./helm/bank \
  --namespace bank
```

Это позволяет обнаружить ошибки Helm-шаблонов до фактического обновления release.

---

# Тестирование приложения

Запустить все Java-тесты:

```bash
mvn test
```

Отдельный сервис:

```bash
mvn -pl accounts-service test
mvn -pl cash-service test
mvn -pl transfer-service test
mvn -pl notifications-service test
mvn -pl gateway-api test
mvn -pl front-ui test
```

---

# Типы тестов

| Тип         | Технологии                            |
| ----------- | ------------------------------------- |
| Unit        | JUnit 5 + Mockito                     |
| Integration | Testcontainers + MockMvc              |
| Contract    | Spring Cloud Contract                 |
| Helm        | Helm lint + Helm template + Helm test |

Helm Tests проверяют корректность взаимодействия уже развёрнутых Kubernetes-сервисов.

Они не заменяют Java unit/integration/contract tests, а проверяют инфраструктурный уровень после установки Helm release.

---

# Contract Tests

Для контрактных тестов используются Spring Cloud Contract Stub Runner.

Например:

```text
AccountsClientContractTest
NotificationsClientContractTest
```

Для контрактных тестов адрес downstream-сервиса задаётся непосредственно через test properties.

Пример:

```properties
accounts-service.url=http://localhost:8080
```

и:

```properties
notifications-service.url=http://localhost:8081
```

OAuth2 Client Credentials в контрактных тестах изолируется через тестовую конфигурацию и mock `OAuth2AuthorizedClientManager`.

---

# Docker Compose

Docker Compose больше не является способом развёртывания всего приложения.

Он может использоваться только для локальной разработки инфраструктуры:

```text
PostgreSQL
Keycloak
```

Основным способом запуска приложения согласно заданию является:

```text
Kubernetes + Helm
```

Микросервисы разворачиваются в Kubernetes.

Например:

```text
Gateway
   |
   +----> http://accounts-service:8080
   |
   +----> http://cash-service:8080
   |
   +----> http://transfer-service:8080
```

---

# Externalized Configuration

Используются штатные Kubernetes-механизмы:

```text
ConfigMap
Secret
```

Пример:

```text
ConfigMap
    |
    +-- POSTGRES_HOST
    +-- POSTGRES_DB
    +-- POSTGRES_SCHEMA
    +-- KEYCLOAK_ISSUER_URI
    +-- ACCOUNTS_URL
    +-- NOTIFICATIONS_URL

Secret
    |
    +-- POSTGRES_PASSWORD
    +-- CASH_SERVICE_SECRET
    +-- TRANSFER_SERVICE_SECRET
```

---

# Используемые паттерны

| Паттерн                    | Реализация                              |
| -------------------------- | --------------------------------------- |
| API Gateway                | Spring Cloud Gateway                    |
| Service Discovery          | Kubernetes Service + DNS                |
| Externalized Configuration | ConfigMap                               |
| Secrets Management         | Kubernetes Secret                       |
| Database per Service       | PostgreSQL schemas                      |
| Database Deployment        | Kubernetes StatefulSet                  |
| Microservice Deployment    | Kubernetes Deployment                   |
| Saga Pattern               | cash-service, transfer-service          |
| Outbox Pattern             | cash-service, transfer-service          |
| Idempotency                | accounts-service, notifications-service |
| OAuth2 / JWT               | Keycloak                                |
| Authorization Code Flow    | front-ui                                |
| Client Credentials Flow    | микросервисы                            |

---

# Жизненный цикл приложения

Основной сценарий запуска:

```text
1. Запустить локальный Kubernetes
        ↓
2. Собрать Java-проект
        ↓
3. Собрать Docker images
        ↓
4. Создать namespace bank
        ↓
5. Выполнить helm lint
        ↓
6. Установить umbrella Helm chart
        ↓
7. Kubernetes создаёт PostgreSQL
        ↓
8. Kubernetes создаёт Keycloak
        ↓
9. Kubernetes создаёт микросервисы
        ↓
10. Kubernetes создаёт Services
        ↓
11. Kubernetes DNS обеспечивает Service Discovery
        ↓
12. Liquibase создаёт схемы и таблицы
        ↓
13. Запустить Helm Tests
        ↓
14. Front UI → Gateway
        ↓
15. Gateway → микросервисы
        ↓
16. Микросервисы → Keycloak / другие микросервисы
```

---

# Быстрый запуск

После запуска Kubernetes:

```bash
kubectl create namespace bank
```

Сборка:

```bash
mvn clean package -DskipTests
```

Проверка Helm:

```bash
helm lint ./helm/bank
```

Установка:

```bash
helm upgrade --install bank ./helm/bank \
  --namespace bank \
  --create-namespace
```

Проверка:

```bash
kubectl get pods -n bank
kubectl get svc -n bank
kubectl get statefulsets -n bank
```

После того как все основные Pod находятся в состоянии `Running`, запустить Helm Tests:

```bash
helm test bank -n bank
```

Успешным считается результат:

```text
Phase: Succeeded
```

для каждого тестового suite.

После выполнения тестов проверить:

```bash
kubectl get pods -n bank
```

Тестовые Pod могут иметь статус:

```text
Completed
```

что является нормальным поведением Helm Tests.
