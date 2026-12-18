package com.krug.friendservice.controller;

import com.krug.friendservice.model.api.response.ErrorApiResponse;
import com.krug.friendservice.model.api.response.GetReferralCodeApiResponse;
import com.krug.friendservice.security.Authenticated;
import com.krug.friendservice.service.GetReferralCodeService;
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

@Path("/me/referral-code")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
@RequiredArgsConstructor
public class ReferralController {

    private final GetReferralCodeService service;

    @GET
    @Operation(summary = "Получить свой реферальный код",
            description = "ID пользователя берётся из поля sub в JWT. Повторный запрос возвращает тот же код.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Реферальный код текущего пользователя",
            content = @Content(schema = @Schema(implementation = GetReferralCodeApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"referral_code":"DEMO0003"}
                            """)))
    @ApiResponse(responseCode = "401", description = "Токен отсутствует, отклонён или пользователь не найден",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(type = "string", example = "Bearer")),
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1101,"message":"Требуется действующий токен пользователя"}
                            """)))
    @ApiResponse(responseCode = "500", description = "Ошибка сервера",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":9999,"message":"Внутренняя ошибка сервера"}
                            """)))
    public GetReferralCodeApiResponse getReferralCode(@Context SecurityContext security) {
        return service.getReferralCode(Long.parseLong(security.getUserPrincipal().getName()));
    }
}
