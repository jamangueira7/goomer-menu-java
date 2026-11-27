package com.goomer.menu.audit.http;

import com.goomer.menu.audit.application.ListAuditLogsUseCase;
import com.goomer.menu.audit.application.ListAuditLogsUseCase.Page;
import com.goomer.menu.audit.application.ListAuditLogsUseCase.Query;
import com.goomer.menu.auth.application.AuthPorts.AuthContext;
import com.goomer.menu.shared.http.HttpKit;
import com.goomer.menu.shared.http.InvalidRequestException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Auditoria")
@SecurityRequirement(name = "bearerAuth")
public class AuditController {
  private final ListAuditLogsUseCase list;

  public AuditController(ListAuditLogsUseCase list) {
    this.list = list;
  }

  @GetMapping("/api/v1/users/{id}/audit-logs")
  @Operation(summary = "Log de auditoria de um usuário por período (mais recente primeiro)")
  public Page auditLogs(
      AuthContext auth,
      @Parameter(description = "Usuário cujas ações se quer ver") @PathVariable String id,
      @Parameter(
              description = "Dia inicial (AAAA-MM-DD), no fuso do restaurante",
              example = "2026-11-25")
          @RequestParam(required = false)
          String dateIni,
      @Parameter(description = "Dia final, inclusivo; sem ele, vai até agora")
          @RequestParam(required = false)
          String dateEnd,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String perPage) {
    if (dateIni == null) {
      throw new InvalidRequestException(Map.of("dateIni", HttpKit.REQUIRED));
    }
    return list.execute(
        auth.restaurantId(),
        HttpKit.routeId(id),
        new Query(
            dateIni,
            HttpKit.queryText(dateEnd),
            HttpKit.queryInt("page", page),
            HttpKit.queryInt("perPage", perPage)));
  }
}
