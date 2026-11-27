package com.apiforge.controller;

import com.apiforge.dto.UserCreateRequest;
import com.apiforge.dto.UserPageResponse;
import com.apiforge.dto.UserResponse;
import com.apiforge.dto.UserUpdateRequest;
import com.apiforge.exception.InvalidRequestException;
import com.apiforge.service.UserService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private static final Set<String> SORTABLE_FIELDS = Set.of(
            "id", "userId", "fullName", "email", "enabled", "createdAt", "updatedAt");
    private static final String ID_FIELD = "userId";

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public UserPageResponse findAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {
        if (page < 0) {
            throw new InvalidRequestException("page must be non-negative");
        }
        if (size < 1 || size > 100) {
            throw new InvalidRequestException("size must be between 1 and 100");
        }

        Page<UserResponse> result = userService.findAll(
                PageRequest.of(page, size, parseSort(sort)));
        return new UserPageResponse(
                result.getContent(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.getSize(),
                result.getNumber(),
                result.isFirst(),
                result.isLast(),
                result.isEmpty());
    }

    @GetMapping("/{userId}")
    public UserResponse findById(@PathVariable Long userId) {
        return userService.findById(userId);
    }

    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody UserCreateRequest request) {
        return ResponseEntity.status(201).body(userService.create(request));
    }

    @PutMapping("/{userId}")
    public UserResponse update(@PathVariable Long userId,
                               @Valid @RequestBody UserUpdateRequest request) {
        return userService.update(userId, request);
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> deactivate(@PathVariable Long userId) {
        userService.deactivate(userId);
        return ResponseEntity.noContent().build();
    }

    private Sort parseSort(String sort) {
        String[] parts = sort.split(",", -1);
        if (parts.length != 2) {
            throw new InvalidRequestException("sort must use the format field,direction");
        }

        String requestedField = parts[0].trim();
        String direction = parts[1].trim();
        if (!SORTABLE_FIELDS.contains(requestedField)) {
            throw new InvalidRequestException("sort field is not supported");
        }
        if (!direction.equalsIgnoreCase("asc") && !direction.equalsIgnoreCase("desc")) {
            throw new InvalidRequestException("sort direction must be asc or desc");
        }

        Sort requestedSort = Sort.by(
                Sort.Direction.fromString(direction),
                requestedField.equals("id") ? ID_FIELD : requestedField);
        if (!requestedField.equals("id") && !requestedField.equals(ID_FIELD)) {
            requestedSort = requestedSort.and(Sort.by(Sort.Direction.ASC, ID_FIELD));
        }
        return requestedSort;
    }
}
