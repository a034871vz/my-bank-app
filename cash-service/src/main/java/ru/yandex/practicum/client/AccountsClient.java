package ru.yandex.practicum.client;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import ru.yandex.practicum.dto.AccountDto;
import ru.yandex.practicum.exception.ValidationException;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountsClient {

    private final RestClient.Builder restClientBuilder;

    @Value("${services.accounts.url:http://localhost:8083}")
    private String accountsUrl;

    public AccountDto changeBalance(String login, int amount, String idempotencyKey) {
        log.info("Accounts: изменение баланса для {} на {}, key={}", login, amount, idempotencyKey);

        Map<String, Object> body = new HashMap<>();
        body.put("amount", amount);
        body.put("idempotencyKey", idempotencyKey);

        return restClientBuilder
                .baseUrl(accountsUrl)
                .build()
                .post()
                .uri("/accounts/{login}/balance", login)
                .header("Content-Type", "application/json")
                .body(body)
                .retrieve()
                .onStatus(
                        status -> status.is4xxClientError() || status.is5xxServerError(),
                        (request, response) -> {
                            String respBody = new String(response.getBody().readAllBytes());
                            log.error("Ошибка сервиса Accounts: {} - {}", response.getStatusCode(), respBody);
                            throw new ValidationException("Ошибка сервиса Accounts: " + respBody);
                        }
                )
                .body(AccountDto.class);
    }
}