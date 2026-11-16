package model;

import exception.InvalidInputException;
import util.Validator;

public abstract class User {

    public static final String ROLE_PASSENGER = "PASSENGER";
    public static final String ROLE_ADMIN = "ADMIN";

    private final String userId;
    private String name;
    private String email;
    private String phone;
    private String credential;
    private int age;
    private String gender;

    protected User(
            String userId,
            String name,
            String email,
            String phone,
            String credential,
            int age,
            String gender) {
        this.userId = Validator.requireNonEmpty(userId, "User ID");
        this.name = Validator.requireNonEmpty(name, "Name");
        this.email = Validator.validateEmail(email);
        this.phone = Validator.validatePhone(phone);
        this.credential = Validator.requireNonEmpty(credential, "Credential");
        this.age = Validator.validateAge(age);
        this.gender = Validator.validateGender(gender);
    }

    public abstract String getRole();

    public abstract String getExtraField();

    public String displayProfile() {
        return String.format("[%s] %s (%s) | Email: %s | Phone: %s | Age/Gender: %d/%s",
                getRole(), name, userId, email, phone, age, gender);
    }

    public String getUserId() { return userId; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getCredential() { return credential; }
    public int getAge() { return age; }
    public String getGender() { return gender; }

    public void setName(String name) { this.name = Validator.requireNonEmpty(name, "Name"); }
    public void setEmail(String email) { this.email = Validator.validateEmail(email); }
    public void setPhone(String phone) { this.phone = Validator.validatePhone(phone); }
    public void setCredential(String credential) { this.credential = Validator.requireNonEmpty(credential, "Credential"); }
    public void setAge(int age) { this.age = Validator.validateAge(age); }
    public void setGender(String gender) { this.gender = Validator.validateGender(gender); }

    public String[] toCsvRow() {
        return new String[] {
            userId, getRole(), name, email, phone, credential,
            String.valueOf(age), gender, getExtraField()
        };
    }

    public static User fromCsvRow(String[] r) {
        if (r == null || r.length != 9) {
            throw new InvalidInputException("Invalid user row length.");
        }
        String role = r[1].trim().toUpperCase();
        int age = Integer.parseInt(r[6].trim());
        if (ROLE_ADMIN.equals(role)) {
            return new Admin(r[0], r[2], r[3], r[4], r[5], age, r[7], r[8]);
        } else if (ROLE_PASSENGER.equals(role)) {
            return new Passenger(r[0], r[2], r[3], r[4], r[5], age, r[7], r[8]);
        }
        throw new InvalidInputException("Unknown user role: " + role);
    }
}
