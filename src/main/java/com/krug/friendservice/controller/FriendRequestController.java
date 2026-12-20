package com.krug.friendservice.controller;

import com.krug.friendservice.model.api.request.SendFriendRequestRequest;
import com.krug.friendservice.model.api.response.ErrorApiResponse;
import com.krug.friendservice.model.api.response.FriendRequestDecisionApiResponse;
import com.krug.friendservice.model.api.response.FriendRequestSentApiResponse;
import com.krug.friendservice.model.api.response.GetIncomingFriendRequestsApiResponse;
import com.krug.friendservice.model.api.response.GetOutgoingFriendRequestsApiResponse;
import com.krug.friendservice.model.api.response.ValidationErrorApiResponse;
import com.krug.friendservice.security.Authenticated;
import com.krug.friendservice.service.AcceptFriendRequestService;
import com.krug.friendservice.service.CancelFriendRequestService;
import com.krug.friendservice.service.GetIncomingFriendRequestsService;
import com.krug.friendservice.service.GetOutgoingFriendRequestsService;
import com.krug.friendservice.service.RejectFriendRequestService;
import com.krug.friendservice.service.SendFriendRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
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

    private final SendFriendRequestService sendService;
    private final GetIncomingFriendRequestsService getIncomingService;
    private final GetOutgoingFriendRequestsService getOutgoingService;
    private final AcceptFriendRequestService acceptService;
    private final RejectFriendRequestService rejectService;
    private final CancelFriendRequestService cancelService;

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Отправить заявку в друзья",
            description = "Отправителем считается текущий пользователь. Повторная отправка своей открытой заявки "
                    + "возвращает 200 и ту же запись без изменений. Встречная открытая заявка даёт 409. "
                    + "После отклонения или отмены можно отправить новую заявку.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Заявка отправлена, включая допустимый повтор своей открытой заявки",
            content = @Content(schema = @Schema(implementation = FriendRequestSentApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"id":41,"requester_id":2,"recipient_id":3,"status":"pending"}
                            """)))
    @ApiResponse(responseCode = "400", description = "Заявка самому себе либо невалидное тело запроса",
            content = @Content(schema = @Schema(oneOf = {ErrorApiResponse.class, ValidationErrorApiResponse.class}),
                    examples = {
                            @ExampleObject(name = "selfRequest", summary = "Заявка самому себе",
                                    value = """
                                            {"error_code":1404,"message":"Нельзя отправить заявку в друзья самому себе"}
                                            """),
                            @ExampleObject(name = "validation", summary = "Невалидное тело запроса",
                                    value = """
                                            {"error_code":9001,"message":"Ошибка валидации запроса","field_errors":[{"field":"request.recipient_id","message":"Не указан идентификатор получателя"}]}
                                            """)}))
    @ApiResponse(responseCode = "401", description = "Токен отсутствует, отклонён или пользователь не найден",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(type = "string", example = "Bearer")),
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1101,"message":"Требуется действующий токен пользователя"}
                            """)))
    @ApiResponse(responseCode = "404", description = "Получатель не найден",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1405,"message":"Получатель не найден"}
                            """)))
    @ApiResponse(responseCode = "409", description = "Дружба уже существует либо есть открытая встречная заявка",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = {
                            @ExampleObject(name = "friendshipExists", summary = "Дружба уже есть",
                                    value = """
                                            {"error_code":1406,"message":"Дружба между пользователями уже существует"}
                                            """),
                            @ExampleObject(name = "counterRequest", summary = "Открытая встречная заявка",
                                    value = """
                                            {"error_code":1407,"message":"Уже есть открытая встречная заявка в друзья"}
                                            """)}))
    @ApiResponse(responseCode = "500", description = "Ошибка сервера",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":9999,"message":"Внутренняя ошибка сервера"}
                            """)))
    public FriendRequestSentApiResponse send(
            @Valid @NotNull SendFriendRequestRequest request,
            @Context SecurityContext security) {
        return sendService.send(currentUserId(security), request);
    }

    @GET
    @Path("incoming")
    @Operation(summary = "Получить входящие заявки в друзья",
            description = "Открытые (pending) заявки, адресованные текущему пользователю, по возрастанию ID. "
                    + "Свои исходящие, чужие и закрытые заявки не возвращаются.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Список входящих заявок текущего пользователя",
            content = @Content(schema = @Schema(implementation = GetIncomingFriendRequestsApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"items":[{"id":41,"requester_id":2,"status":"pending"}]}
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
    public GetIncomingFriendRequestsApiResponse getIncoming(@Context SecurityContext security) {
        return getIncomingService.getIncoming(currentUserId(security));
    }

    @GET
    @Path("outgoing")
    @Operation(summary = "Получить исходящие заявки в друзья",
            description = "Открытые (pending) заявки, отправленные текущим пользователем, по возрастанию ID. "
                    + "При отсутствии открытых заявок возвращается пустой список.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Список исходящих заявок текущего пользователя",
            content = @Content(schema = @Schema(implementation = GetOutgoingFriendRequestsApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"items":[{"id":41,"recipient_id":3,"status":"pending"}]}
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
    public GetOutgoingFriendRequestsApiResponse getOutgoing(@Context SecurityContext security) {
        return getOutgoingService.getOutgoing(currentUserId(security));
    }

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

    @DELETE
    @Path("{id}")
    @Operation(summary = "Отменить свою заявку в друзья",
            description = "Отменить может только отправитель и только открытую (pending) заявку. Заявка остаётся "
                    + "в истории со статусом cancelled. Повторная отмена возвращает 200 без изменений. "
                    + "После отмены можно отправить новую заявку в обе стороны.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Заявка отменена, включая повторную отмену",
            content = @Content(schema = @Schema(implementation = FriendRequestDecisionApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"id":41,"status":"cancelled"}
                            """)))
    @ApiResponse(responseCode = "401", description = "Токен отсутствует, отклонён или пользователь не найден",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(type = "string", example = "Bearer")),
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1101,"message":"Требуется действующий токен пользователя"}
                            """)))
    @ApiResponse(responseCode = "403", description = "Текущий пользователь не отправитель заявки",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1408,"message":"Отменить заявку может только её отправитель"}
                            """)))
    @ApiResponse(responseCode = "404", description = "Заявка не найдена",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1401,"message":"Заявка в друзья не найдена"}
                            """)))
    @ApiResponse(responseCode = "409", description = "Заявка уже принята или отклонена",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":1409,"message":"Отменить можно только заявку в статусе pending"}
                            """)))
    @ApiResponse(responseCode = "500", description = "Ошибка сервера",
            content = @Content(schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"error_code":9999,"message":"Внутренняя ошибка сервера"}
                            """)))
    public FriendRequestDecisionApiResponse cancel(
            @Parameter(description = "ID заявки", example = "41") @PathParam("id") long requestId,
            @Context SecurityContext security) {
        return cancelService.cancel(currentUserId(security), requestId);
    }

    private static long currentUserId(SecurityContext security) {
        return Long.parseLong(security.getUserPrincipal().getName());
    }
}
