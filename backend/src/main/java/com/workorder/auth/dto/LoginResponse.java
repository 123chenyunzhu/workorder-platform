package com.workorder.auth.dto;

public record LoginResponse(String token, long expiresIn, UserView user) {
}
