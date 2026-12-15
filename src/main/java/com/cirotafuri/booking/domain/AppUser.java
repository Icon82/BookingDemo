package com.cirotafuri.booking.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "users")
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 120)
    private String email;

    @Column(nullable = false, length = 80)
    private String fullName;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Role role;

    private boolean active = true;

    /** Gli utenti demo non si possono disattivare né declassare: la demo resta sempre accessibile. */
    private boolean demo;

    @Column(length = 80)
    private String company;

    private LocalDateTime createdAt;

    protected AppUser() { }

    public AppUser(String email, String fullName, String passwordHash, Role role, boolean demo, String company, LocalDateTime createdAt) {
        this.email = email;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.role = role;
        this.demo = demo;
        this.company = company;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public boolean isDemo() { return demo; }
    public String getCompany() { return company; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
