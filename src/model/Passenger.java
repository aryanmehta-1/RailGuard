package model;

import util.Validator;

/**
 * Concrete Passenger user with a default berth preference.
 */
public class Passenger extends User {

    private String preferredBerth;

    public Passenger(
            String userId,
            String name,
            String email,
            String phone,
            String credential,
            int age,
            String gender,
            String preferredBerth) {
        super(userId, name, email, phone, credential, age, gender);
        this.preferredBerth = Validator.validateBerthPreference(preferredBerth);
    }

    @Override
    public String getRole() {
        return ROLE_PASSENGER;
    }

    @Override
    public String getExtraField() {
        return preferredBerth;
    }

    public String getPreferredBerth() {
        return preferredBerth;
    }

    public void setPreferredBerth(String preferredBerth) {
        this.preferredBerth = Validator.validateBerthPreference(preferredBerth);
    }

    @Override
    public String displayProfile() {
        return super.displayProfile() + " | Default Berth Pref: " + preferredBerth;
    }
}
