// ApiResponse.java
package com.qicard.docstore.common.base;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

import java.time.Instant;

@Getter
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Standard response envelope used by all DocStore API endpoints")
public class ApiResponse<T> {

    @Schema(description = "Whether the request succeeded.", example = "true")
    private final boolean success;

    @Schema(description = "Response payload — null on error.")
    private final T data;

    @Schema(description = "Error details — null on success.")
    private final Object error;

    @Schema(description = "UTC timestamp of the response.", example = "2026-04-30T10:15:30Z")
    private final Instant timestamp;

    private ApiResponse(boolean success, T data, Object error) {
        this.success = success;
        this.data = data;
        this.error = error;
        this.timestamp = Instant.now();
    }

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, data, null);
    }

    public static <T> ApiResponse<T> failure(Object error) {
        return new ApiResponse<>(false, null, error);
    }
}