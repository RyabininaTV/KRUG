package com.krug.friendservice.exception;

import com.krug.friendservice.model.api.response.ErrorApiResponse;
import com.krug.friendservice.model.api.response.ValidationErrorApiResponse;
import com.krug.friendservice.model.api.response.ValidationErrorApiResponse.FieldErrorItemApiResponse;
import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import lombok.extern.slf4j.Slf4j;
import org.glassfish.jersey.server.ResourceConfig;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.StreamSupport;

import static com.krug.friendservice.exception.SystemErrorType.ACCESS_DENIED;
import static com.krug.friendservice.exception.SystemErrorType.INTERNAL_ERROR;
import static com.krug.friendservice.exception.SystemErrorType.VALIDATION_ERROR;

@Slf4j
public final class GlobalExceptionHandler {

    private GlobalExceptionHandler() {}

    public static void register(ResourceConfig config) {
        config.register(Business.class).register(Validation.class).register(JacksonParse.class)
                .register(JacksonMismatchedInput.class).register(JacksonInvalidFormat.class)
                .register(BadRequest.class).register(Forbidden.class).register(Unexpected.class);
    }

    public static class Business implements ExceptionMapper<BusinessLogicException> {
        @Override
        public Response toResponse(BusinessLogicException exception) {
            BusinessErrorType type = exception.getErrorType();
            Response.ResponseBuilder response = json(type.getStatus(), new ErrorApiResponse(type.getCode(), type.getMessage()));
            if (type.getStatus() == 401) {
                response.header("WWW-Authenticate", "Bearer");
            }
            return response.build();
        }
    }

    @jakarta.annotation.Priority(1)
    public static class Validation implements ExceptionMapper<ConstraintViolationException> {
        @Override
        public Response toResponse(ConstraintViolationException exception) {
            boolean invalidReturn = exception.getConstraintViolations().stream()
                    .flatMap(violation -> StreamSupport.stream(violation.getPropertyPath().spliterator(), false))
                    .anyMatch(node -> node.getKind() == ElementKind.RETURN_VALUE);
            if (invalidReturn) {
                return unexpected(exception);
            }
            List<FieldErrorItemApiResponse> fields = exception.getConstraintViolations().stream()
                    .map(violation -> new FieldErrorItemApiResponse(violation.getPropertyPath().toString()
                            .replaceFirst("^[^.]+\\.", "").replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                            .toLowerCase(Locale.ROOT), violation.getMessage()))
                    .sorted(Comparator.comparing(FieldErrorItemApiResponse::field)
                            .thenComparing(FieldErrorItemApiResponse::message))
                    .toList();
            return validation(fields);
        }
    }

    public static class BadRequest implements ExceptionMapper<BadRequestException> {
        @Override
        public Response toResponse(BadRequestException exception) {
            return validation(List.of());
        }
    }

    /**
     * Ошибки чтения JSON от Jackson приводятся к формату валидации 9001 с пустым field_errors.
     * Типы выбраны строго read-side: ошибки сериализации ответов ими не покрываются и остаются 500.
     * Приоритет 1 нужен, чтобы на общем типе JsonParseException проектный маппер обошёл
     * встроенный маппер jersey-media-json-jackson, отвечающий text/plain.
     */
    @jakarta.annotation.Priority(1)
    public static class JacksonParse implements ExceptionMapper<JsonParseException> {
        @Override
        public Response toResponse(JsonParseException exception) {
            return validation(List.of());
        }
    }

    @jakarta.annotation.Priority(1)
    public static class JacksonMismatchedInput implements ExceptionMapper<MismatchedInputException> {
        @Override
        public Response toResponse(MismatchedInputException exception) {
            return validation(List.of());
        }
    }

    @jakarta.annotation.Priority(1)
    public static class JacksonInvalidFormat implements ExceptionMapper<InvalidFormatException> {
        @Override
        public Response toResponse(InvalidFormatException exception) {
            return validation(List.of());
        }
    }

    public static class Forbidden implements ExceptionMapper<ForbiddenException> {
        @Override
        public Response toResponse(ForbiddenException exception) {
            return systemError(ACCESS_DENIED);
        }
    }

    public static class Unexpected implements ExceptionMapper<Exception> {
        @Override
        public Response toResponse(Exception exception) {
            if (exception instanceof WebApplicationException web && web.getResponse().getStatus() < 500) {
                return web.getResponse();
            }
            return unexpected(exception);
        }
    }

    private static Response validation(List<FieldErrorItemApiResponse> fields) {
        return json(VALIDATION_ERROR.getStatus(), new ValidationErrorApiResponse(
                VALIDATION_ERROR.getCode(), VALIDATION_ERROR.getMessage(), fields)).build();
    }

    private static Response unexpected(Exception exception) {
        log.error("Unexpected request failure", exception);
        return systemError(INTERNAL_ERROR);
    }

    private static Response systemError(SystemErrorType type) {
        return json(type.getStatus(), new ErrorApiResponse(type.getCode(), type.getMessage())).build();
    }

    private static Response.ResponseBuilder json(int status, Object body) {
        return Response.status(status).type(MediaType.APPLICATION_JSON_TYPE).entity(body);
    }
}
