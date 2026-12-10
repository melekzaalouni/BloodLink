package tn.bloodlink.donor.access;

/**
 * The rule that proves a doctor or a blood bank manager works at an institution. The default (SharedWorkCodePolicy) is ONE code per institution,
 * given by the institution to its staff. To use a personal code per person later, provide another bean implementing this interface
 * (and mark it @Primary); the sign-up controller only calls these methods.
 */
public interface WorkCodePolicy {
    /** A new code for a newly created institution. */
    String newInstitutionCode();

    /** True if what the person typed proves they work at this institution. name and email are given for policies that issue personal codes. */
    boolean accepts(Place institution, String personName, String personEmail, String presentedCode);

    /** Brute-force protection: too many wrong codes for this institution recently. */
    boolean tooManyFailures(Place institution);

    void recordFailure(Place institution);
}
