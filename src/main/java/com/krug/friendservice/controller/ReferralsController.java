package com.krug.friendservice.controller;

import com.krug.friendservice.model.api.response.ErrorApiResponse;
import com.krug.friendservice.model.api.response.GetReferralsApiResponse;
import com.krug.friendservice.security.Authenticated;
import com.krug.friendservice.service.GetReferralsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.SecurityContext;
import lombok.RequiredArgsConstructor;

@Path("/me/referrals")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
@RequiredArgsConstructor
public class ReferralsController {

    private final GetReferralsService service;

    @GET
    @Operation(summary = "Получить приглашённых мной пользователей",
            description = "Возвращает список зарегистрированных по коду текущего пользователя и их число.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Список приглашённых",
            content = @Content(schema = @Schema(implementation = GetReferralsApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"items":[{"id":6,"username":"user6"}],"total":1}
                            """)))
    @ApiResponse(responseCode = "401", description = "Токен отсутствует, отклонён или пользователь не найден",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(type = "string", example = "Bearer")),
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class)))
    @ApiResponse(responseCode = "500", description = "Ошибка сервера",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class)))
    public GetReferralsApiResponse getReferrals(@Context SecurityContext security) {
        return service.getReferrals(Long.parseLong(security.getUserPrincipal().getName()));
    }
}
