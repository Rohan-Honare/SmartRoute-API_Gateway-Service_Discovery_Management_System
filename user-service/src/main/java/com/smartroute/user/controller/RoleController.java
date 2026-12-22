package com.smartroute.user.controller;

import com.smartroute.user.service.UserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Lists the role names (ADMIN only, enforced in SecurityConfig). */
@RestController
@RequestMapping("/api/roles")
public class RoleController {

    private final UserService userService;

    public RoleController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public List<String> list() {
        return userService.listRoleNames();
    }
}
