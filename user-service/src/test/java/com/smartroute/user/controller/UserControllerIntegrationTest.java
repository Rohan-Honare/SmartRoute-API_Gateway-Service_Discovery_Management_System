package com.smartroute.user.controller;

import com.smartroute.user.entity.Role;
import com.smartroute.user.entity.User;
import com.smartroute.user.repository.RoleRepository;
import com.smartroute.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Full-stack tests for the admin endpoints (list, roles, status, delete) and the own-profile endpoints. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanUsers() {
        userRepository.deleteAll();
    }

    private static RequestPostProcessor asAdmin(long id) {
        return jwt().jwt(j -> j.subject(String.valueOf(id)))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_USER"));
    }

    private static RequestPostProcessor asUser(long id) {
        return jwt().jwt(j -> j.subject(String.valueOf(id)))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    private User saveUser(String email, String password, String... roleNames) {
        User user = new User();
        user.setFullName("Person " + email);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setEnabled(true);
        for (String roleName : roleNames) {
            user.getRoles().add(roleRepository.findByName(roleName).orElseThrow());
        }
        return userRepository.save(user);
    }

    @Test
    void adminCanListUsersWithPaging() throws Exception {
        saveUser("alpha@example.com", "Passw0rdX", Role.USER);
        saveUser("beta@example.com", "Passw0rdX", Role.USER);

        mockMvc.perform(get("/api/users").param("size", "1").param("sort", "email,asc").with(asAdmin(999)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].email").value("alpha@example.com"))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false));
    }

    @Test
    void adminCanFilterBySearchRoleAndEnabled() throws Exception {
        saveUser("alpha@example.com", "Passw0rdX", Role.USER);
        saveUser("boss@example.com", "Passw0rdX", Role.USER, Role.ADMIN);
        User off = saveUser("off@example.com", "Passw0rdX", Role.USER);
        off.setEnabled(false);
        userRepository.save(off);

        mockMvc.perform(get("/api/users").param("role", "ADMIN").with(asAdmin(999)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].email").value("boss@example.com"));

        mockMvc.perform(get("/api/users").param("enabled", "false").with(asAdmin(999)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].email").value("off@example.com"));

        mockMvc.perform(get("/api/users").param("search", "ALPH").with(asAdmin(999)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].email").value("alpha@example.com"));
    }

    @Test
    void unknownSortFieldReturns400() throws Exception {
        mockMvc.perform(get("/api/users").param("sort", "passwordHash,asc").with(asAdmin(999)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void normalUserGets403OnAdminList() throws Exception {
        mockMvc.perform(get("/api/users").with(asUser(5)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.path").value("/api/users"));
    }

    @Test
    void adminListsRoles() throws Exception {
        mockMvc.perform(get("/api/roles").with(asAdmin(999)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("ADMIN"))
                .andExpect(jsonPath("$[1]").value("USER"));
    }

    @Test
    void adminCanUpdateRoles() throws Exception {
        User target = saveUser("target@example.com", "Passw0rdX", Role.USER);

        mockMvc.perform(put("/api/users/" + target.getId() + "/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"ADMIN\",\"USER\"]}")
                        .with(asAdmin(999)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("ADMIN"))
                .andExpect(jsonPath("$.roles[1]").value("USER"));
    }

    @Test
    void updateRolesWithUnknownRoleReturns400() throws Exception {
        User target = saveUser("target@example.com", "Passw0rdX", Role.USER);

        mockMvc.perform(put("/api/users/" + target.getId() + "/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"SUPERHERO\"]}")
                        .with(asAdmin(999)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateRolesWithEmptyListReturns400() throws Exception {
        User target = saveUser("target@example.com", "Passw0rdX", Role.USER);

        mockMvc.perform(put("/api/users/" + target.getId() + "/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[]}")
                        .with(asAdmin(999)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.roles").exists());
    }

    @Test
    void lastAdminCannotLoseAdminRole() throws Exception {
        User onlyAdmin = saveUser("only@example.com", "Passw0rdX", Role.ADMIN, Role.USER);

        mockMvc.perform(put("/api/users/" + onlyAdmin.getId() + "/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"USER\"]}")
                        .with(asAdmin(999)))
                .andExpect(status().isConflict());
    }

    @Test
    void adminCanDisableUser() throws Exception {
        User target = saveUser("target@example.com", "Passw0rdX", Role.USER);

        mockMvc.perform(put("/api/users/" + target.getId() + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}")
                        .with(asAdmin(999)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
    }

    @Test
    void adminCannotDisableSelf() throws Exception {
        User admin = saveUser("admin@example.com", "Passw0rdX", Role.ADMIN, Role.USER);

        mockMvc.perform(put("/api/users/" + admin.getId() + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}")
                        .with(asAdmin(admin.getId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminCanDeleteUserButNotSelf() throws Exception {
        User admin = saveUser("admin@example.com", "Passw0rdX", Role.ADMIN, Role.USER);
        User target = saveUser("target@example.com", "Passw0rdX", Role.USER);

        mockMvc.perform(delete("/api/users/" + admin.getId()).with(asAdmin(admin.getId())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/users/" + target.getId()).with(asAdmin(admin.getId())))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/users/" + target.getId()).with(asAdmin(admin.getId())))
                .andExpect(status().isNotFound());
    }

    @Test
    void userCanUpdateOwnProfile() throws Exception {
        User user = saveUser("me@example.com", "Passw0rdX", Role.USER);

        mockMvc.perform(put("/api/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"New Name\",\"phone\":\"12345\"}")
                        .with(asUser(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("New Name"))
                .andExpect(jsonPath("$.phone").value("12345"));
    }

    @Test
    void userCanChangePasswordOnlyWithCorrectCurrentPassword() throws Exception {
        User user = saveUser("pw@example.com", "Passw0rdX", Role.USER);

        mockMvc.perform(put("/api/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"WrongPass1\",\"newPassword\":\"NewPassw0rd\"}")
                        .with(asUser(user.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Current password is incorrect"));

        mockMvc.perform(put("/api/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Passw0rdX\",\"newPassword\":\"NewPassw0rd\"}")
                        .with(asUser(user.getId())))
                .andExpect(status().isNoContent());
    }
}
