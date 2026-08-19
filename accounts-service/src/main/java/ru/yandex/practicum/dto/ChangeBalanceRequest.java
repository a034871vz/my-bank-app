package ru.yandex.practicum.dto;

public record ChangeBalanceRequest(
        Integer amount,

        String idempotencyKey
) {
}