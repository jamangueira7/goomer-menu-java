package com.goomer.menu.menu.domain;

import com.goomer.menu.shared.domain.Timezone;

/** Restaurante: o fuso dele decide o "agora" do cardápio e os dias do log de auditoria. */
public record Restaurant(long id, String name, Timezone timezone) {}
