package model;

import exception.RailGuardException;
import util.Validator;

/**
 * Admin account associated with a railway operations department.
 */
public class Admin extends User {

    private final String department;

    public Admin(String userId, String name, String email, String phone,
                 String credential, int age, String gender, String department)
            throws RailGuardException {
        super(userId, name, email, phone, credential, age, gender);
        this.department = (department == null || department.trim().isEmpty())
                ? "OPERATIONS" : Validator.requireNonEmpty(department, "Department");
    }

    @Override public String getRole() { return ROLE_ADMIN; }
    @Override public String getExtraField() { return department; }
    public String getDepartment() { return department; }

    @Override
    public String displayProfile() {
        return super.displayProfile() + " | Dept: " + department;
    }
}