package com.okj.tracker.repository;

import com.okj.tracker.model.entity.User;
import com.okj.tracker.model.enums.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    List<User> findByActiveTrueOrderByDisplayNameAsc();

    List<User> findAllByOrderByDisplayNameAsc();

    List<User> findByRoleAndActiveTrue(UserRole role);

    boolean existsByUsername(String username);

    boolean existsByUsernameAndIdNot(String username, Long id);
}
