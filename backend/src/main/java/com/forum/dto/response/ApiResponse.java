package com.forum.dto.response;

import com.forum.enums.ToastType;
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
    private ToastType type = ToastType.UNKNOWN;
    private String message;
    private Map<String, Object> data;

    public ApiResponse(String status, ToastType type, String message) {
        this.status = status;
        this.type = type;
        this.message = message;
        this.data = null;
    }
    
    public static ApiResponse success(String message) {
        return new ApiResponse("ok", ToastType.SUCCESS, message, null);
    }
    
    public static ApiResponse success(String message, Map<String, Object> data) {
        return new ApiResponse("ok", ToastType.SUCCESS, message, data);
    }
    
    public static ApiResponse error(String message) {
        return new ApiResponse("error", ToastType.ERROR, message, null);
    }
    
    public static ApiResponse error(String message, Map<String, Object> data) {
        return new ApiResponse("error", ToastType.ERROR, message, data);
    }
}
