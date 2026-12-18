package com.krug.friendservice.controller;

import com.krug.friendservice.model.api.response.ErrorApiResponse;
import com.krug.friendservice.model.api.response.FriendRequestDecisionApiResponse;
import com.krug.friendservice.security.Authenticated;
import com.krug.friendservice.service.AcceptFriendRequestService;
import com.krug.friendservice.service.RejectFriendRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.SecurityContext;
import lombok.RequiredArgsConstructor;

@Path("/friend-requests")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
@RequiredArgsConstructor
public class FriendRequestController {

    private final AcceptFriendRequestService acceptService;
    private final RejectFriendRequestService rejectService;

    @POST
    @Path("{id}/accept")
    @Operation(summary = "Принять заявку в друзья",
            description = "Принять может только получатель. Создаётся одна взаимная дружба. "
                    + "Повторное принятие возвращает 200 без новых записей и не восстанавливает удалённую дружбу.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Заявка принята",
            content = @Content(schema = @Schema(implementation = FriendRequestDecisionApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"id":41,"status":"accepted"}
                            """)))
    @ApiResponse(responseCode = "401", description = "Токен отсутствует, отклонён или пользователь не найден",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(type = "string", example = "Bearer")),
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1101,"message":"Требуется действующий токен пользователя"}
                            """)))
    @ApiResponse(responseCode = "403", description = "Текущий пользователь не получатель заявки",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1402,"message":"Решение по заявке может принять только её получатель"}
                            """)))
    @ApiResponse(responseCode = "404", description = "Заявка не найдена",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1401,"message":"Заявка в друзья не найдена"}
                            """)))
    @ApiResponse(responseCode = "409", description = "Заявка уже отклонена или отменена",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1403,"message":"По заявке уже принято другое решение"}
                            """)))
    @ApiResponse(responseCode = "500", description = "Ошибка сервера",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":9999,"message":"Внутренняя ошибка сервера"}
                            """)))
    public FriendRequestDecisionApiResponse accept(
            @Parameter(description = "ID заявки", example = "41") @PathParam("id") long requestId,
            @Context SecurityContext security) {
        return acceptService.accept(currentUserId(security), requestId);
    }

    @POST
    @Path("{id}/reject")
    @Operation(summary = "Отклонить заявку в друзья",
            description = "Отклонить может только получатель. Дружба не создаётся, заявка сохраняется в истории, "
                    + "отправитель может отправить новую. Повторное отклонение возвращает 200.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Заявка отклонена",
            content = @Content(schema = @Schema(implementation = FriendRequestDecisionApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"id":41,"status":"rejected"}
                            """)))
    @ApiResponse(responseCode = "401", description = "Токен отсутствует, отклонён или пользователь не найден",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(type = "string", example = "Bearer")),
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1101,"message":"Требуется действующий токен пользователя"}
                            """)))
    @ApiResponse(responseCode = "403", description = "Текущий пользователь не получатель заявки",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1402,"message":"Решение по заявке может принять только её получатель"}
                            """)))
    @ApiResponse(responseCode = "404", description = "Заявка не найдена",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1401,"message":"Заявка в друзья не найдена"}
                            """)))
    @ApiResponse(responseCode = "409", description = "Заявка уже принята или отменена",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1403,"message":"По заявке уже принято другое решение"}
                            """)))
    @ApiResponse(responseCode = "500", description = "Ошибка сервера",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":9999,"message":"Внутренняя ошибка сервера"}
                            """)))
    public FriendRequestDecisionApiResponse reject(
            @Parameter(description = "ID заявки", example = "41") @PathParam("id") long requestId,
            @Context SecurityContext security) {
        return rejectService.reject(currentUserId(security), requestId);
    }

    private static long currentUserId(SecurityContext security) {
        return Long.parseLong(security.getUserPrincipal().getName());
    }
}