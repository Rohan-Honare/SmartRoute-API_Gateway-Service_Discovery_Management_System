package com.smartroute.user.repository;

import com.smartroute.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

/**
 * Data access for users. {@link JpaSpecificationExecutor} adds {@code findAll(Specification, Pageable)}
 * which is used for the dynamic search / filter / pagination of the admin user list.
 */
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByRoles_Name(String roleName);

    long countByRoles_NameAndEnabled(String roleName, boolean enabled);
}
