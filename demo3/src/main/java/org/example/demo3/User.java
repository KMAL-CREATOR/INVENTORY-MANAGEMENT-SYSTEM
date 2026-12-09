package org.example.demo3;

public class User {
    private int userId;
    private String username;
    private String fullName;
    private String phone;
    private String role;

    public User(int userId, String username, String fullName, String phone, String role) {
        this.userId = userId;
        this.username = username;
        this.fullName = fullName;
        this.phone = phone;
        this.role = role;
    }

    public User(String username, String fullName, String phone, String role) {
        this(0, username, fullName, phone, role);
    }

    public int getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }

    public String getRole() {
        return role;
    }

    public boolean isOwner() {
        return "OWNER".equalsIgnoreCase(role);
    }
}