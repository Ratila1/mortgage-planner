package dev.nosurprise.profile;

/** Profile has not been filled in: 404 PROFILE_NOT_FOUND for internal callers. */
public class ProfileNotFoundException extends RuntimeException {

    public ProfileNotFoundException() {
        super("customer profile is not filled in");
    }
}
