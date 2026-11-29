package com.fitpulse.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fitpulse.model.User;
import com.fitpulse.model.enums.Role;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

/**
 * Dedicated response DTO for User representations.
 * Completely omits password, passwordHash, soft-delete flags, and lazy entity collections
 * to guarantee zero credential or internal metadata leakage across API responses.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserResponseDto {

    private Long id;
    private String name;
    private String email;
    private Role role;
    private String avatarUrl;
    private Boolean isActive;
    private Integer totalXp;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public UserResponseDto() {
    }

    public UserResponseDto(Long id, String name, String email, Role role,
                           String avatarUrl, Boolean isActive, Integer totalXp,
                           String status, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.role = role;
        this.avatarUrl = avatarUrl;
        this.isActive = isActive;
        this.totalXp = totalXp;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static UserResponseDto fromEntity(User user) {
        if (user == null) {
            return null;
        }
        boolean active = user.getIsActive() == null || Boolean.TRUE.equals(user.getIsActive());
        return new UserResponseDto(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getAvatarUrl(),
                active,
                user.getTotalXp(),
                active ? "ACTIVE" : "INACTIVE",
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    public static List<UserResponseDto> fromEntities(List<User> users) {
        if (users == null || users.isEmpty()) {
            return Collections.emptyList();
        }
        return users.stream()
                .map(UserResponseDto::fromEntity)
                .toList();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean active) {
        isActive = active;
    }

    public Integer getTotalXp() {
        return totalXp;
    }

    public void setTotalXp(Integer totalXp) {
        this.totalXp = totalXp;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
