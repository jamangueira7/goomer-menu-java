package com.goomer.menu.shared.domain;

/**
 * Dia da semana e hora locais de um restaurante (minutos livres, não só de 15 em 15).
 *
 * @param minuteOfDay minutos desde a meia-noite local
 * @param time hora local {@code HH:mm:ss}, pronta para comparar com colunas {@code time}
 * @param iso data e hora locais com o deslocamento do fuso (ex.: 2026-12-02T18:30:00-03:00)
 */
public record LocalMoment(Weekday weekday, int minuteOfDay, String time, String iso) {}
