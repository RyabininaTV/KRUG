package com.krug.friendservice.controller;

import com.krug.friendservice.model.api.request.RegisterUserApiRequest;
import com.krug.friendservice.model.api.response.ErrorApiResponse;
import com.krug.friendservice.model.api.response.RegisterUserApiResponse;
import com.krug.friendservice.model.api.response.ValidationErrorApiResponse;
import com.krug.friendservice.service.RegisterUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import lombok.RequiredArgsConstructor;

@Path("/users")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@RequiredArgsConstructor
public class UserController {

    private final RegisterUserService service;

    @POST
    @Operation(summary = "Зарегистрировать пользователя",
            description = "Создаёт пользователя и постоянный код. При переданном коде записывает приглашение.")
    @ApiResponse(responseCode = "200", description = "Пользователь зарегистрирован",
            content = @Content(schema = @Schema(implementation = RegisterUserApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"id":6,"username":"user6","referral_code":"K7M2Q9AZ","inviter_id":1}
                            """)))
    @ApiResponse(responseCode = "400", description = "Невалидный запрос или неизвестный код приглашения",
            content = @Content(schema = @Schema(oneOf = {ErrorApiResponse.class, ValidationErrorApiResponse.class})))
    @ApiResponse(responseCode = "409", description = "Логин уже занят",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class)))
    @ApiResponse(responseCode = "500", description = "Ошибка сервера",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class)))
    public RegisterUserApiResponse register(
            @RequestBody(required = true, content = @Content(schema = @Schema(implementation = RegisterUserApiRequest.class)))
            @Valid @NotNull RegisterUserApiRequest request) {
        return service.register(request);
    }
}
