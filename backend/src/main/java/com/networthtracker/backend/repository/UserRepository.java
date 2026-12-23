package com.networthtracker.backend.repository;

import com.networthtracker.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

// database access for users. spring writes the SQL from the method names.
public interface UserRepository extends JpaRepository<User, Integer> {

    // look up a user by email (used at login)
    Optional<User> findByEmail(String email);

    // look up a user by username
    Optional<User> findByUsername(String username);

    // true if an email is already taken (used at register)
    boolean existsByEmail(String email);

    // true if a username is already taken (used at register)
    boolean existsByUsername(String username);

    /**
     * Everyone who owns at least one asset or owes at least one liability — who
     * the monthly snapshot job visits (6.2). Someone who has entered nothing yet
     * is skipped rather than given a row of zeros every month: their chart would
     * open on a flat line that reads as "I was broke" when it means "I had not
     * started". Expressed once, here, instead of as a test inside the loop.
     */
    @Query("SELECT u FROM User u WHERE EXISTS (SELECT 1 FROM Asset a WHERE a.user = u) "
            + "OR EXISTS (SELECT 1 FROM Liability l WHERE l.user = u)")
    List<User> findAllWithHoldings();
}
