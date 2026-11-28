package model;

import exception.RailGuardException;
import util.Validator;


/**
 * Abstract base user model for Passenger and Admin accounts with CSV serialization.
 */
public abstract class User {

    public static final String ROLE_PASSENGER = "PASSENGER";
    public static final String ROLE_ADMIN = "ADMIN";

    private final String userId;
    private String name;
    private final String email;
    private String phone;
    private final String credential;
    private int age;
    private final String gender;

    protected User(String userId, String name, String email, String phone,
                   String credential, int age, String gender) throws RailGuardException {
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

    public void setName(String name) throws RailGuardException { this.name = Validator.requireNonEmpty(name, "Name"); }
    public void setPhone(String phone) throws RailGuardException { this.phone = Validator.validatePhone(phone); }
    public void setAge(int age) throws RailGuardException { this.age = Validator.validateAge(age); }

    public String[] toCsvRow() {
        return new String[] {
            userId, getRole(), name, email, phone, credential,
            String.valueOf(age), gender, getExtraField()
        };
    }

    public static User fromCsvRow(String[] r) throws RailGuardException {
        if (r == null || r.length != 9) throw new RailGuardException("Invalid user row.");
        String role = r[1].trim().toUpperCase();
        int age = Validator.parseIntSafe(r[6], -1);
        if (ROLE_ADMIN.equals(role)) return new Admin(r[0], r[2], r[3], r[4], r[5], age, r[7], r[8]);
        if (ROLE_PASSENGER.equals(role)) return new Passenger(r[0], r[2], r[3], r[4], r[5], age, r[7], r[8]);
        throw new RailGuardException("Unknown user role: " + role);
    }
}