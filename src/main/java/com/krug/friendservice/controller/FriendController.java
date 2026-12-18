package com.krug.friendservice.controller;

import com.krug.friendservice.model.api.response.ErrorApiResponse;
import com.krug.friendservice.model.api.response.GetFriendsApiResponse;
import com.krug.friendservice.security.Authenticated;
import com.krug.friendservice.service.DeleteFriendService;
import com.krug.friendservice.service.GetFriendsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.SecurityContext;
import lombok.RequiredArgsConstructor;

@Path("/me/friends")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
@RequiredArgsConstructor
public class FriendController {

    private final GetFriendsService getFriendsService;
    private final DeleteFriendService deleteFriendService;

    @GET
    @Operation(summary = "Получить список своих друзей",
            description = "Только актуальные дружеские связи текущего пользователя, каждый друг один раз.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Список друзей текущего пользователя",
            content = @Content(schema = @Schema(implementation = GetFriendsApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"items":[{"id":2,"username":"user2"}]}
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
    public GetFriendsApiResponse getFriends(@Context SecurityContext security) {
        return getFriendsService.getFriends(currentUserId(security));
    }

    @DELETE
    @Path("{friendId}")
    @Operation(summary = "Удалить пользователя из друзей",
            description = "Дружба удаляется у обоих участников. Повторное удаление тоже возвращает 204. "
                    + "Заявки и реферальные связи не затрагиваются.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "204", description = "Дружбы между пользователями больше нет")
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
    public void deleteFriend(
            @Parameter(description = "ID друга", example = "2") @PathParam("friendId") long friendId,
            @Context SecurityContext security) {
        deleteFriendService.deleteFriend(currentUserId(security), friendId);
    }

    private static long currentUserId(SecurityContext security) {
        return Long.parseLong(security.getUserPrincipal().getName());
    }
}