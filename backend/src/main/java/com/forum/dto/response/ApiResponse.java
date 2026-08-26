package com.forum.dto.response;

import com.forum.enums.NotificationType;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse {
    private String status;
    private NotificationType type = NotificationType.UNKNOWN;
    private String message;
    private Object data;

    public ApiResponse(String status, NotificationType type, String message) {
        this.status = status;
        this.type = type;
        this.message = message;
        this.data = null;
    }
    
    public static ApiResponse success(String message) {
        return new ApiResponse("ok", NotificationType.SUCCESS, message, null);
    }
    
    public static ApiResponse success(String message, Object data) {
        return new ApiResponse("ok", NotificationType.SUCCESS, message, data);
    }
    
    public static ApiResponse error(String message) {
        return new ApiResponse("error", NotificationType.ERROR, message, null);
    }
    
    public static ApiResponse error(String message, Object data) {
        return new ApiResponse("error", NotificationType.ERROR, message, data);
    }
}
