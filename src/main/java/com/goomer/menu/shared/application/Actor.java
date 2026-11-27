package com.goomer.menu.shared.application;

/**
 * Quem fez a ação: vem do token (usuário, e-mail e restaurante) e da requisição (IP).
 *
 * @param ip IP da requisição, ou {@code null} quando não há requisição (seed, create-admin)
 */
public record Actor(long userId, String email, long restaurantId, String ip) {}
