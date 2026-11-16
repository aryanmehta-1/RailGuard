package service;

import dao.Repository;
import exception.RailGuardException;
import java.io.File;
import java.util.List;
import model.Admin;
import model.Passenger;
import model.User;
import util.FileHelper;
import util.IdGenerator;
import util.Validator;

public class AccountService {

    private final Repository<User> userRepo;
    private final File auditFile;

    public AccountService(Repository<User> userRepo, File auditFile) {
        this.userRepo = userRepo;
        this.auditFile = auditFile;
    }

    public Passenger registerPassenger(
            String name, String email, String phone, String password,
            int age, String gender, String preferredBerth) throws RailGuardException {

        String cleanEmail = Validator.validateEmail(email);
        List<User> existing = userRepo.findWhere(u -> u.getEmail().equalsIgnoreCase(cleanEmail));
        if (!existing.isEmpty()) {
            throw new RailGuardException("DUPLICATE_EMAIL", "Email already registered: " + cleanEmail);
        }

        String salt = Validator.generateSalt();
        String cred = Validator.makeCredential(password, salt);
        String userId = IdGenerator.nextUserId("P");
        Passenger passenger = new Passenger(userId, name, cleanEmail, phone, cred, age, gender, preferredBerth);
        userRepo.save(passenger);
        FileHelper.appendAudit(auditFile, "USER_REGISTER", userId + " (" + cleanEmail + ")");
        return passenger;
    }

    public User login(String email, String password) throws RailGuardException {
        String cleanEmail = Validator.validateEmail(email);
        List<User> matches = userRepo.findWhere(u -> u.getEmail().equalsIgnoreCase(cleanEmail));
        if (matches.isEmpty()) {
            throw new RailGuardException("AUTH_FAILED", "Invalid email or password.");
        }
        User user = matches.get(0);
        if (!Validator.verifyCredential(password, user.getCredential())) {
            throw new RailGuardException("AUTH_FAILED", "Invalid email or password.");
        }
        FileHelper.appendAudit(auditFile, "USER_LOGIN", user.getUserId() + " role=" + user.getRole());
        return user;
    }

    public void updatePassengerProfile(Passenger passenger, String name, String phone, int age, String berthPref)
            throws RailGuardException {
        if (name != null && !name.trim().isEmpty()) passenger.setName(name);
        if (phone != null && !phone.trim().isEmpty()) passenger.setPhone(phone);
        if (age > 0) passenger.setAge(age);
        if (berthPref != null && !berthPref.trim().isEmpty()) passenger.setPreferredBerth(berthPref);
        userRepo.save(passenger);
        FileHelper.appendAudit(auditFile, "PROFILE_UPDATE", passenger.getUserId());
    }

    public void ensureDefaultAdmin() throws RailGuardException {
        List<User> admins = userRepo.findWhere(u -> User.ROLE_ADMIN.equals(u.getRole()));
        if (admins.isEmpty()) {
            String salt = Validator.generateSalt();
            String cred = Validator.makeCredential("admin123", salt);
            Admin admin = new Admin("ADM1001", "System Admin", "admin@railguard.edu",
                    "9999999999", cred, 35, "M", "OPERATIONS");
            userRepo.save(admin);
            FileHelper.appendAudit(auditFile, "SEED_ADMIN", "Created default admin ADM1001");
        }
    }
}
