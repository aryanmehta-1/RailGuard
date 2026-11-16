package model;

import util.Validator;

public class Admin extends User {

    private String department;

    public Admin(
            String userId,
            String name,
            String email,
            String phone,
            String credential,
            int age,
            String gender,
            String department) {
        super(userId, name, email, phone, credential, age, gender);
        this.department = (department == null || department.trim().isEmpty())
                ? "OPERATIONS" : Validator.requireNonEmpty(department, "Department");
    }

    @Override
    public String getRole() {
        return ROLE_ADMIN;
    }

    @Override
    public String getExtraField() {
        return department;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = Validator.requireNonEmpty(department, "Department");
    }

    @Override
    public String displayProfile() {
        return super.displayProfile() + " | Dept: " + department;
    }
}
