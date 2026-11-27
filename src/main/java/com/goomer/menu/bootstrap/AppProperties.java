package com.goomer.menu.bootstrap;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuração lida do ambiente (12-factor; os segredos nunca vão para o Git).
 *
 * @param jwtSecret JWT_SECRET, com pelo menos 32 caracteres
 * @param resetUrl APP_RESET_URL, o link do e-mail de redefinição (ganha ?token=)
 * @param mailFrom MAIL_FROM, o remetente dos e-mails
 */
@ConfigurationProperties("goomer")
public record AppProperties(String jwtSecret, String resetUrl, String mailFrom) {}
