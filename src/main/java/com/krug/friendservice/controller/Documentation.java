package com.krug.friendservice.controller;

import io.swagger.v3.jaxrs2.Reader;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.core.util.Json;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.io.InputStream;
import java.util.Map;
import java.util.Set;

@Path("/")
public class Documentation {
    private static final String ASSETS = "/META-INF/resources/webjars/swagger-ui/5.17.14/";
    private static final Map<String, String> TYPES = Map.of(
            "swagger-ui.css", "text/css",
            "swagger-ui-bundle.js", "application/javascript"
    );

    @GET
    @Path("openapi")
    @Produces(MediaType.APPLICATION_JSON)
    public String openApi() {
        OpenAPI spec = new OpenAPI().info(new Info().title("Friend Service").version("0.1.0"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                                .description("JWT внешнего издателя с подписью RS256. Введите токен без префикса Bearer.")));
        return Json.pretty(new Reader(spec).read(Set.of(
                ReferralController.class, ReferralsController.class, UserController.class,
                FriendRequestController.class, FriendController.class)));
    }

    @GET
    @Path("swagger")
    @Produces(MediaType.TEXT_HTML)
    public String swagger() {
        return """
                <!doctype html>
                <html lang="ru"><head><meta charset="utf-8"><title>Friend Service API</title>
                <link rel="stylesheet" href="/swagger/assets/swagger-ui.css"></head>
                <body><div id="swagger-ui"></div>
                <script src="/swagger/assets/swagger-ui-bundle.js"></script>
                <script>SwaggerUIBundle({url: "/openapi", dom_id: "#swagger-ui"});</script>
                </body></html>
                """;
    }

    @GET
    @Path("swagger/assets/{name}")
    public Response asset(@PathParam("name") String name) {
        String type = TYPES.get(name);
        if (type == null) {
            throw new NotFoundException();
        }
        InputStream resource = Documentation.class.getResourceAsStream(ASSETS + name);
        if (resource == null) {
            throw new NotFoundException();
        }
        return Response.ok(resource, type).build();
    }
}
